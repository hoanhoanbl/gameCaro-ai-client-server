## Why

Đây là change thứ ba trong ba change của `chot-chuc-nang-dem-gio-di-lai-cau-hoa.md` (cầu hòa → đồng hồ → **đi lại**). Hai change đầu đã có cơ chế yêu cầu/đồng ý/từ chối và sự kiện bỏ lượt; người chơi vẫn chưa thể thu hồi một nước đánh nhầm.

## What Changes

- Đi lại: **mỗi ván chỉ thành công một lần, tính chung cho hai bên**; thu hồi về trạng thái ngay trước nước gần nhất của người yêu cầu (thu cả nước đáp lại của đối thủ và các lượt bỏ qua nằm trong khoảng đó). Sau khi đi lại: đồng hồ 30 giây mới, bộ đếm bỏ lượt liên tiếp về 0, quyền đi lại đặt lại khi bắt đầu ván mới.
- Ván qua server: `GameSession` xử lý `UNDO_REQUEST` / `UNDO_ACCEPT` / `UNDO_DECLINE`; server gửi `UNDO_REQUESTED`, `UNDO_DECLINED`, `UNDO_CANCELLED`, `UNDONE`.
  - Đấu AI: đi lại ngay, không cần xin phép. Sau khi kết thúc chỉ được đi lại khi **bot thắng bằng 5 quân** và còn quyền.
  - Hai người qua LAN: đối thủ đồng ý mới đi lại; sau khi kết thúc thì không.
  - Một yêu cầu chờ tại một thời điểm, dùng chung với cầu hòa; đồng hồ vẫn chạy khi chờ; nước đi mới, bỏ lượt hoặc ván kết thúc thì hủy yêu cầu.
- Bot: `GameSession` giữ số phiên bản tăng mỗi lần đi lại; nước bot tính xong chỉ được áp dụng nếu phiên bản còn khớp.
- Hoãn ghi lịch sử: ván đấu AI mà bot thắng bằng 5 quân khi người chơi còn quyền đi lại thì hiển thị kết quả nhưng **chưa ghi**; chốt khi rời ván (`BACK_TO_LOBBY`, chơi lại, mất kết nối/đóng ứng dụng, server tắt có kiểm soát). Mỗi ván chỉ ghi một lần.
- Khách đang đấu AI được gửi `UNDO_REQUEST`.
- Client: nút "Đi lại" ở màn hình ván và trong hộp thoại kết quả (khi đủ điều kiện), hộp thoại đồng ý/từ chối khi đối thủ xin đi lại; `GameModel` gỡ được nước và xóa kết quả. Ván cùng một máy (`LocalGame`): đi lại ngay, chỉ khi ván đang diễn ra.

Không làm: đi lại sau khi ván LAN/cùng một máy đã kết thúc, mở lại trận từ lịch sử, đi lại nhiều lần.

## Capabilities

### New Capabilities
- `undo-move`: đi lại một lần mỗi ván (LAN, đấu AI, cùng một máy), kèm hoãn ghi lịch sử khi thua bot bằng 5 quân.

### Modified Capabilities

## Impact

- `CaroServerProject`: `Command` (bản `caro/common`), `GameSession`, `GameMessages`, `GameCommandController`, `BotPlayer`, `RoomManager`, `Permissions`, `CaroServer`, test mới `UndoTest`; cập nhật test cũ khi cần.
- `CaroClientProject`: `Command` (bản `caro/common`), `GameModel`, `LocalGame`, `GameController`, `LocalGameController`, `ResultDialog`, `UndoRequestDialog` (mới), `game.fxml`, `local-game.fxml`, test tương ứng.
- Tài liệu: `docs/02-kien-truc.md`, `docs/03-giao-thuc.md`. CSDL không đổi (không thêm `EndReason`).
