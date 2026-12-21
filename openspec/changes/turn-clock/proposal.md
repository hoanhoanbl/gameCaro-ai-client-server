## Why

Ván cờ chưa có giới hạn thời gian mỗi lượt: một người treo máy làm đối thủ chờ vô hạn và khóa phòng. Đây là change thứ hai trong ba change của `chot-chuc-nang-dem-gio-di-lai-cau-hoa.md` (cầu hòa → **đồng hồ** → đi lại), mục 1.

## What Changes

- Mỗi lượt có **30 giây**, áp dụng cho ván đấu AI, LAN và hai người cùng một máy. Hết giờ thì **bỏ lượt** (giữ nguyên bàn cờ, lượt chuyển cho bên kia và có đủ 30 giây).
- Chống treo máy: một bên bỏ lượt **liên tiếp 3 lần** (chưa đánh nước nào ở giữa) thì **thua** với lý do mới `TIMEOUT`.
- Server (`GameSession`) quyết định hết giờ bằng bộ hẹn giờ có thể thay thế khi test (`TurnClock`). Server gửi `TURN_TIMER|symbol|secondsLeft` mỗi khi bắt đầu lượt và `TURN_SKIPPED|skipped|next|consecutive` khi bỏ lượt; client chỉ đếm ngược để hiển thị.
- Bỏ lượt là **sự kiện riêng**, không phải nước đi: không tăng số nước, mã hóa trong danh sách nước của khán giả (`SKIP,X`), tua lại hiểu được. Bot nhận `TURN_SKIPPED` để đánh tiếp.
- Client LAN/bot: nhãn đếm ngược trong màn hình ván. Client cùng một máy: `LocalGame` tự xử lý hết giờ và bỏ lượt, `LocalGameController` chạy đếm ngược.
- Mở rộng ENUM `reason` của `matches` và `match_history` thêm `TIMEOUT` (kèm migration cho CSDL đã tạo). Hiển thị `TIMEOUT` ở hộp thoại kết quả và lịch sử.

Không làm: tùy chọn tắt đồng hồ hoặc đổi thời gian, đi lại.

## Capabilities

### New Capabilities
- `turn-clock`: đồng hồ mỗi lượt, bỏ lượt khi hết giờ và thua do bỏ lượt liên tiếp.

### Modified Capabilities

## Impact

- `CaroServerProject`: `EndReason`, `GameResult`, `Command` (bản `caro/common`), `GameSession`, `TurnClock` (mới), `GameSessionFactory`, `GameMessages`, `BotPlayer`, `MatchDao`, `HistoryDao`, `db/schema.sql`, test mới `TurnClockTest`.
- `CaroClientProject`: `EndReason`, `GameResult`, `Command` (bản `caro/common`), `GameModel`, `LocalGame`, `GameController`, `LocalGameController`, `ResultDialog`, `HistoryItem`, `TurnCountdown` (mới), `game.fxml`, `local-game.fxml`, test tương ứng.
- Tài liệu: `docs/02-kien-truc.md`, `docs/03-giao-thuc.md`, `docs/04-co-so-du-lieu.md`.
