## Context

`GameSession` là trọng tài của ván LAN/bot, khóa trạng thái bằng `this`, gửi thông điệp trong khóa và gọi recorder/listener ngoài khóa. `LocalGame` xử lý ván cùng một máy tại client. `BotPlayer` chỉ phản ứng với `MOVED` và `GAME_START`. Danh sách nước của khán giả mã hóa `X,r,c;O,r,c` và client giả định hai bên đánh xen kẽ.

## Goals / Non-Goals

**Goals:** đồng hồ 30 giây mỗi lượt cho cả ba chế độ; bỏ lượt khi hết giờ; thua do bỏ lượt liên tiếp; test được không cần chờ thật.
**Non-Goals:** tùy chọn tắt/đổi thời gian; đi lại; đồng hồ tổng cả ván.

## Decisions

1. **`TurnClock` (interface) tách khỏi `GameSession`**: `nowMillis()` và `schedule(Runnable, delayMs)` trả về hàm hủy. Bản `system()` dùng một `ScheduledThreadPoolExecutor` daemon dùng chung (`removeOnCancelPolicy`); test dùng đồng hồ giả tự chạy các tác vụ đến hạn khi `advance`.
2. **Hai constructor**: constructor 5 tham số cũ **không bật đồng hồ** (giữ nguyên test hiện có và mọi nơi tạo session tay); constructor mới nhận `TurnClock` và số giây mỗi lượt. `GameSessionFactory` (đường chạy thật) truyền `TurnClock.system()` và `GameSession.TURN_SECONDS = 30`.
3. **Chống hẹn giờ cũ bằng `turnSeq`**: mỗi lần bắt đầu lượt (`start`, sau nước đi, sau bỏ lượt, `restart`) tăng `turnSeq`, hủy tác vụ cũ, hẹn tác vụ mới mang `seq`. Khi chạy, tác vụ lấy khóa session và bỏ qua nếu `seq` không khớp hoặc ván đã kết thúc. Nước đi và hết giờ đến gần nhau thì ai vào khóa trước thắng (đúng "theo thứ tự nhận được").
4. **`finish()` hủy đồng hồ**; vì mọi đường kết thúc (thắng, đầu hàng, rời, hòa, thua do bỏ lượt) đi qua `finish()` nên đồng hồ luôn dừng khi ván kết thúc, rời phòng hay mất kết nối.
5. **Bỏ lượt**: `skipped[X/O]++`; nếu đạt `MAX_CONSECUTIVE_SKIPS = 3` thì `finish(GameResult.win(đối thủ, TIMEOUT))` và chỉ gửi `GAME_OVER`; ngược lại đổi lượt, hủy đề nghị hòa đang chờ (`DRAW_CANCELLED`), gửi `TURN_SKIPPED|skipped|next|consecutive` cho cả hai và khán giả rồi bắt đầu lượt mới. Nước đi hợp lệ đặt bộ đếm của chính bên đó về 0; `restart()` đặt cả hai về 0.
6. **Đồng bộ đếm ngược**: `TURN_TIMER|symbol|secondsLeft` gửi ngay sau `GAME_START`/`MOVED`/`TURN_SKIPPED` cho cả hai và khán giả; khán giả vào giữa ván nhận số giây còn lại tính từ mốc hết hạn trên server (không gửi mốc tuyệt đối). Lượt của bot cũng được đếm giờ.
7. **Danh sách nước dạng sự kiện**: `moveHistory` thêm mục `SKIP,X` cho mỗi lần bỏ lượt (client cũ bỏ qua vì không đủ 3 phần). `moveCount` vẫn chỉ đếm nước đánh thật nên số nước lưu lịch sử không tính lượt bỏ qua. `GameModel` giữ một danh sách sự kiện: bước tua = sự kiện (nước hoặc bỏ lượt); bỏ lượt không đổi bàn; nhãn "Nước thứ N" dùng số nước đánh thật.
8. **Bot**: `BotPlayer.send` coi `TURN_SKIPPED` như `MOVED` để đặt lịch đánh tiếp. Nước bot tính xong sau khi hết giờ bị `GameSession` từ chối `NOT_YOUR_TURN` như thường.
9. **Lý do `TIMEOUT`** thêm vào `EndReason` (hai bản `caro/common`), `schema.sql`, `MatchDao`/`HistoryDao` (tạo bảng + `ALTER … MODIFY reason ENUM` idempotent), `ResultDialog`, `HistoryItem`.
10. **Lệnh mới**: `TURN_TIMER`, `TURN_SKIPPED` là server → client, đặt sau `QUIT` trong `Command` (hai bản), không đụng `Permissions.CLIENT_COMMANDS`.
11. **Client**: `TurnCountdown` (thuần, không phụ thuộc JavaFX Timeline) giữ `secondsLeft`, `set(n)`, `tick()`, `stop()`. `GameController` cập nhật từ `TURN_TIMER`, tự trừ mỗi giây bằng `Timeline`, dừng khi `GAME_OVER`/`GAME_START` đổi trạng thái; số giây không tin vào đồng hồ máy khác. `LocalGame` có `skipTurn()` (bỏ lượt, đếm liên tiếp, thua `TIMEOUT` ở lần 3) và `LocalGameController` gọi nó khi đếm ngược về 0; ván mới/kết thúc đặt lại đồng hồ.

## Risks / Trade-offs

- [Bot tính quá 30 giây] → lượt bot bị bỏ, người chơi đánh tiếp; nước trễ của bot bị từ chối. Thực tế AIEngine nhanh hơn nhiều.
- [Server chạy một scheduler dùng chung] → tác vụ chỉ lấy khóa session và gửi vài thông điệp, nhẹ; recorder/listener vẫn gọi ngoài khóa.
- [Client đếm ngược lệch vài trăm ms so với server] → chấp nhận: server là bên quyết định, client chỉ hiển thị và được đồng bộ lại ở mỗi lượt.
- [Ván cùng một máy không có server] → `LocalGame` tự xử lý, đồng hồ chỉ chạy khi cửa sổ mở.
