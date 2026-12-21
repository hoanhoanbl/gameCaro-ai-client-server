## Context

`GameSession` là trọng tài duy nhất của ván LAN/bot, khóa trạng thái bằng `this`; recorder và listener chạy ngoài khóa. `moveHistory` đã lưu cả nước đánh (`X,r,c`) lẫn lượt bỏ qua (`SKIP,X`) (change `turn-clock`). Cầu hòa (`draw-offer`) đã có cơ chế một yêu cầu chờ. `BotPlayer` tính nước ở luồng riêng rồi gọi `handleMove`. `LocalGame` xử lý ván cùng một máy tại client.

## Goals / Non-Goals

**Goals:** đi lại một lần mỗi ván cho cả ba chế độ; không để bot đánh nước cũ sau khi đi lại; không ghi lịch sử một kết quả có thể bị hủy.
**Non-Goals:** đi lại nhiều lần; đi lại ván đã kết thúc (trừ thua bot bằng `FIVE`); mở lại trận từ lịch sử; lưu kết quả chờ chốt khi server sập.

## Decisions

1. **Quy tắc thu hồi:** tìm nước đánh thật gần nhất của người yêu cầu trong `moveHistory` (bỏ qua `SKIP`), cắt danh sách từ vị trí đó (gồm nước đáp lại và lượt bỏ qua phía sau), gỡ các quân tương ứng khỏi bàn, tính lại `moveCount`. Lượt trả cho người yêu cầu. Chưa đánh nước nào → `ERROR|UNDO_NOTHING`.
2. **Một lần mỗi ván, chung hai bên:** cờ `undoUsed` đặt khi đi lại thành công, xóa trong `restart()`. Bị từ chối hoặc bị hủy không đặt cờ. Đã dùng → `ERROR|UNDO_USED`.
3. **Yêu cầu dùng chung với cầu hòa:** thêm `undoRequestedBy`. Đề nghị hòa khi có yêu cầu đi lại chờ → `DRAW_PENDING`; xin đi lại khi có đề nghị hòa hoặc yêu cầu đi lại chờ → `UNDO_PENDING`. Nước đi mới, lượt bỏ qua → hủy cả hai loại và gửi `UNDO_CANCELLED` / `DRAW_CANCELLED`. Ván kết thúc chỉ xóa cờ (GAME_OVER đã đủ để client đóng hộp thoại), như cầu hòa. Đồng hồ không dừng khi chờ.
4. **Phân nhánh theo chế độ** (trong `handleUndoRequest`): ván đang diễn ra + đối thủ là bot → đi lại ngay; ván đang diễn ra + hai người → gửi `UNDO_REQUESTED|tên` cho đối thủ, chờ `UNDO_ACCEPT`; ván đã kết thúc → chỉ khi đối thủ là bot, `reason == FIVE` và bot thắng, còn quyền; ngoài ra `ERROR|UNDO_NOT_ALLOWED`. Khán giả không có session theo `findSessionOf` nên nhận `NO_GAME`.
5. **Thông điệp `UNDONE|symbol|steps|next`:** `steps` là số mục (nước + lượt bỏ qua) bị gỡ khỏi danh sách; client gỡ đúng chừng đó mục và dựng lại bàn từ phần còn lại. Gửi cho cả hai người và khán giả. Sau đó `startTurnClock()` gửi `TURN_TIMER` mới. Đi lại sau khi ván kết thúc xóa `result`, `GameCommandController` đưa phòng về `PLAYING` (giống `REMATCH`).
6. **Chống bot đánh nước cũ:** `GameSession.version` (tăng mỗi lần đi lại, đọc có khóa). `BotPlayer.play` đọc `version()` rồi mới lấy `boardSnapshot()` và gọi `handleMove(bot, r, c, version)`; khác phiên bản thì bỏ qua lặng lẽ. Vòng kiểm tra "người đánh trong lúc bot tính" của `BotPlayer.run` so sánh cả `moveCount` lẫn `version`, vì đi lại rồi đánh lại có thể đưa `moveCount` về đúng giá trị cũ.
7. **Hoãn ghi lịch sử:** `finish()` tạo `EndedGame` (tên, đối thủ bot, mức, kết quả, số nước, thời điểm) ngay trong khóa; `afterGameEnded` (ngoài khóa) nhận nó. Nếu `!undoUsed`, ván có bot, `FIVE` và bot thắng, người chơi không phải khách → giữ ở `deferred`, **không ghi** nhưng vẫn gọi listener (phòng chuyển `FINISHED`). Ngược lại ghi ngay. `commitDeferred()` lấy `deferred` trong khóa (một lần duy nhất) rồi ghi ngoài khóa; được gọi từ `BACK_TO_LOBBY`, `handleRematch` (lấy trước `restart()` vì `restart` đổi bên), `handleDisconnect` khi ván đã kết thúc (nên `RoomManager.onDisconnect` gọi cả với ván đã kết thúc), và `RoomManager.commitPendingResults()` trong shutdown hook của `CaroServer`. Đi lại thành công xóa `deferred` và `EndedGame` chưa xử lý, nên `afterGameEnded` đến muộn không ghi và không báo listener. Đánh đổi: server sập khi còn kết quả chờ thì mất kết quả đó.
8. **Lệnh:** `UNDO_REQUEST`, `UNDO_ACCEPT`, `UNDO_DECLINE` khai báo trước `QUIT`; `UNDO_REQUESTED`, `UNDO_DECLINED`, `UNDO_CANCELLED`, `UNDONE` sau. Sửa cả hai bản `Command`. `UNDO_REQUEST` thêm vào `GUEST_IN_GAME_ALLOWED` (khách chỉ đấu bot nên không cần accept/decline).
9. **Client online:** `GameController` giữ `undoPending` (đã xin, chờ trả lời), `undoUsed` (đặt khi nhận `UNDONE`, xóa khi `GAME_START`) và `undoDialog`. Hàm thuần `canUndo(model, vsBot, undoUsed, pending)` quyết định nút bật: ván đang diễn ra và mình đã đánh ít nhất một nước, hoặc ván kết thúc do bot thắng `FIVE`. `ResultDialog` thêm `Choice.UNDO` khi điều kiện đó đúng và trả về `Dialog` để controller đóng khi nhận `UNDONE`. `GameModel.applyUndo` cắt lịch sử, dựng lại bàn, xóa `outcome`.
10. **Cùng một máy:** không phân biệt được ai bấm nên coi người yêu cầu là bên vừa đánh nước gần nhất: `LocalGame.undo()` thu hồi nước đó cùng các lượt bỏ qua sau nó, trả lượt cho bên ấy; một lần mỗi ván; không đi lại sau khi kết thúc. Đồng hồ khởi động lại nhờ `totalMoves` đổi.

## Risks / Trade-offs

- [Yêu cầu và hết giờ xảy ra gần nhau] → cùng một khóa, xử lý theo thứ tự nhận; hết giờ trước thì yêu cầu bị hủy và `UNDO_ACCEPT` nhận `NO_UNDO_REQUEST`.
- [Đối thủ đánh trong lúc người xin đi lại] → nước mới hủy yêu cầu; người xin phải xin lại (chưa mất quyền).
- [Bot đang tính khi người chơi đi lại] → kết quả cũ bị bỏ nhờ phiên bản; bot không đánh vì lượt thuộc người chơi.
- [Mất kết quả khi server sập lúc chờ chốt] → chấp nhận theo tài liệu chốt chức năng.
