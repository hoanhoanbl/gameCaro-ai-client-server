## Why

Ván người–người chưa có cách kết thúc hòa khi hai bên đồng ý; chỉ có thắng/thua hoặc bàn đầy. Đây là change thứ nhất trong ba change của `chot-chuc-nang-dem-gio-di-lai-cau-hoa.md` (cầu hòa → đồng hồ → đi lại), và dựng sẵn cơ chế yêu cầu/đồng ý/từ chối để change "đi lại" dùng lại.

## What Changes

- Thêm lý do kết thúc `AGREED` (hòa theo thỏa thuận) vào `EndReason` ở cả hai bản `caro/common`.
- Server: `GameSession` xử lý đề nghị hòa (một đề nghị chờ tại một thời điểm, mỗi bên tối đa 3 lần mỗi ván, hủy khi có nước đi mới, không áp dụng với bot). `GameCommandController` nhận `DRAW_OFFER`, `DRAW_ACCEPT`, `DRAW_DECLINE`; server gửi `DRAW_OFFERED`, `DRAW_DECLINED`, `DRAW_CANCELLED`.
- CSDL: mở rộng ENUM `reason` của `matches` và `match_history` thêm `AGREED`, kể cả migration cho CSDL đã tạo.
- Client LAN: nút "Cầu hòa", hộp thoại đồng ý/từ chối khi đối thủ đề nghị, thông báo bị từ chối/hủy.
- Client cùng một máy (`LocalGame`): nút "Cầu hòa", hộp thoại xác nhận cho bên còn lại, không giới hạn số lần.
- Hiển thị lý do `AGREED` ở hộp thoại kết quả và lịch sử.

Không làm: cầu hòa với bot, đồng hồ, đi lại.

## Capabilities

### New Capabilities
- `draw-offer`: cầu hòa theo thỏa thuận giữa hai người chơi (LAN và cùng một máy).

### Modified Capabilities

## Impact

- `CaroServerProject`: `EndReason`, `GameResult`, `Command` (bản `caro/common`), `GameSession`, `GameMessages`, `GameCommandController`, `MatchDao`, `HistoryDao`, `db/schema.sql`, test mới `DrawOfferTest`.
- `CaroClientProject`: `EndReason`, `GameResult`, `Command` (bản `caro/common`), `GameController`, `LocalGame`, `LocalGameController`, `ResultDialog`, `HistoryItem`, `DrawOfferDialog` (mới), `game.fxml`, `local-game.fxml`, test tương ứng.
- Tài liệu: `docs/02-kien-truc.md`, `docs/03-giao-thuc.md`, `docs/04-co-so-du-lieu.md`.
