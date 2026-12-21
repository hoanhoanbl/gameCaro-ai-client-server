## Context

`GameSession` là trọng tài duy nhất của ván LAN/bot, khóa trạng thái bằng `this` và gọi recorder/listener ngoài khóa. `LocalGame` xử lý ván hai người trên cùng một máy tại client, không dùng server. `GameResult.draw()` luôn mang lý do `FULL` ("bàn đầy").

## Goals / Non-Goals

**Goals:** hòa theo thỏa thuận cho ván người–người (LAN và cùng một máy); cơ chế đề nghị/đồng ý/từ chối đủ tổng quát để change "đi lại" dùng lại.
**Non-Goals:** cầu hòa với bot; đồng hồ; đi lại; ghi lịch sử hoãn.

## Decisions

1. **`EndReason.AGREED`** thay vì dùng lại `FULL`, để hòa sau 10 nước không báo "bàn đầy". `GameResult.agreedDraw()` tạo kết quả `winner = null`, `reason = AGREED`.
2. **Trạng thái đề nghị nằm trong `GameSession`**: `drawOfferedBy` (null nếu không có) và bộ đếm `drawOffersX/O`, thao tác trong khóa của session. `restart()` (chơi lại) đặt lại cả ba. `finish()` xóa `drawOfferedBy`.
3. **Một đề nghị chờ tại một thời điểm.** Đề nghị thứ hai khi đang có đề nghị chờ → `ERROR|DRAW_PENDING`. Bị từ chối vẫn tính một lần dùng; tối đa 3 lần mỗi bên mỗi ván → `ERROR|DRAW_LIMIT`.
4. **Có nước đi hợp lệ thì hủy đề nghị chờ** và gửi `DRAW_CANCELLED` cho cả hai (sau `MOVED` để thông báo không bị `applyMove` xóa). Ván kết thúc thì không gửi `DRAW_CANCELLED`; `GAME_OVER` đã đủ để client đóng hộp thoại.
5. **Không cầu hòa với bot:** một trong hai người là bot → `ERROR|DRAW_NOT_ALLOWED`. Khách chỉ đấu bot nên không thêm lệnh vào `GUEST_IN_GAME_ALLOWED`.
6. **Lệnh client → server** (`DRAW_OFFER`, `DRAW_ACCEPT`, `DRAW_DECLINE`) khai báo trước `QUIT` trong `Command` vì `Permissions.CLIENT_COMMANDS` là khoảng `REGISTER..QUIT`; lệnh server → client (`DRAW_OFFERED`, `DRAW_DECLINED`, `DRAW_CANCELLED`) đặt sau. Sửa cả hai bản `caro/common`.
7. **CSDL:** thêm `AGREED` vào ENUM `reason`. `schema.sql` chỉ chạy lần đầu nên `MatchDao.ensureTable` và `HistoryDao.ensureTable` chạy thêm `ALTER TABLE … MODIFY reason ENUM(…)` (idempotent) để CSDL đã có dữ liệu được nâng cấp.
8. **Client LAN:** `GameController` giữ cờ "đã gửi đề nghị" (khóa nút) và tham chiếu hộp thoại đề nghị đang mở. Đóng hộp thoại bằng code (ván kết thúc, đề nghị bị hủy) phải bỏ tham chiếu trước để callback không gửi `DRAW_DECLINE` thừa. Nút ẩn khi khán giả hoặc đấu máy.
9. **Client cùng một máy:** không có server nên `LocalGameController` hỏi bằng hộp thoại xác nhận; đồng ý thì `LocalGame.agreeDraw()` kết thúc ván. Không giới hạn số lần vì hai người ngồi cạnh nhau và không có cách phân biệt ai bấm.

## Risks / Trade-offs

- [Đề nghị bị hủy ngầm khi đối thủ đánh nước mới] → đúng ý "không trả lời = tiếp tục chơi"; client hiện thông báo `DRAW_CANCELLED`.
- [Người mở `ALTER TABLE` trên bảng lớn] → bảng lịch sử của đồ án nhỏ; lỗi chỉ ghi log, server vẫn chạy (trận `AGREED` sẽ không lưu được cho tới khi sửa).
