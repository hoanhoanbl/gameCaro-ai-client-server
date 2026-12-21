## ADDED Requirements

### Requirement: Đề nghị hòa giữa hai người chơi
Trong ván người–người đang diễn ra, `DRAW_OFFER` của một bên SHALL gửi `DRAW_OFFERED|tênNgườiĐềNghị` cho bên còn lại và không gửi gì cho người đề nghị.

#### Scenario: Đề nghị hợp lệ
- **WHEN** An (X) gửi `DRAW_OFFER` khi ván đang diễn ra
- **THEN** Bình nhận `DRAW_OFFERED|an`, An không nhận gì

#### Scenario: Đề nghị khi chưa có ván hoặc ván đã kết thúc
- **WHEN** người chơi gửi `DRAW_OFFER` khi không ở trong ván đang diễn ra
- **THEN** họ nhận `ERROR|NO_GAME|…`

#### Scenario: Đấu với máy
- **WHEN** người chơi gửi `DRAW_OFFER` trong ván với bot
- **THEN** họ nhận `ERROR|DRAW_NOT_ALLOWED|…` và ván không đổi

#### Scenario: Có tham số thừa
- **WHEN** người chơi gửi `DRAW_OFFER|x`
- **THEN** họ nhận `ERROR|BAD_MESSAGE|…`

### Requirement: Một đề nghị chờ tại một thời điểm
Khi đã có đề nghị hòa đang chờ, `DRAW_OFFER` mới từ bất kỳ bên nào SHALL bị từ chối bằng `ERROR|DRAW_PENDING|…`.

#### Scenario: Đề nghị chồng nhau
- **WHEN** An gửi `DRAW_OFFER`, rồi Bình gửi `DRAW_OFFER` trước khi trả lời
- **THEN** Bình nhận `ERROR|DRAW_PENDING|…` và đề nghị của An vẫn đang chờ

### Requirement: Đồng ý hòa kết thúc ván
Bên nhận đề nghị gửi `DRAW_ACCEPT` SHALL kết thúc ván hòa: cả hai nhận `GAME_OVER|DRAW|AGREED|`, phòng chuyển `FINISHED`, kết quả được ghi như mọi ván người–người.

#### Scenario: Đồng ý
- **WHEN** An gửi `DRAW_OFFER`, Bình gửi `DRAW_ACCEPT`
- **THEN** cả hai nhận `GAME_OVER|DRAW|AGREED|` và có đúng một bản ghi trận với `winner = DRAW`, `reason = AGREED`

#### Scenario: Không có đề nghị để đồng ý
- **WHEN** người chơi gửi `DRAW_ACCEPT` khi không có đề nghị chờ
- **THEN** họ nhận `ERROR|NO_DRAW_OFFER|…`

#### Scenario: Tự đồng ý đề nghị của mình
- **WHEN** An gửi `DRAW_OFFER` rồi tự gửi `DRAW_ACCEPT`
- **THEN** An nhận `ERROR|NO_DRAW_OFFER|…` và ván tiếp tục

### Requirement: Từ chối hòa
Bên nhận đề nghị gửi `DRAW_DECLINE` SHALL xóa đề nghị chờ và gửi `DRAW_DECLINED|tênNgườiTừChối` cho người đề nghị; ván tiếp tục.

#### Scenario: Từ chối
- **WHEN** An gửi `DRAW_OFFER`, Bình gửi `DRAW_DECLINE`
- **THEN** An nhận `DRAW_DECLINED|binh`, ván vẫn đang diễn ra và Bình có thể đề nghị hòa

#### Scenario: Từ chối khi không có đề nghị
- **WHEN** người chơi gửi `DRAW_DECLINE` khi không có đề nghị chờ
- **THEN** họ nhận `ERROR|NO_DRAW_OFFER|…`

### Requirement: Giới hạn số lần cầu hòa
Mỗi bên SHALL được đề nghị hòa tối đa 3 lần mỗi ván, kể cả đề nghị bị từ chối hoặc bị hủy; lần thứ tư nhận `ERROR|DRAW_LIMIT|…`. Chơi lại (`REMATCH`) SHALL đặt lại bộ đếm.

#### Scenario: Quá giới hạn
- **WHEN** An đề nghị hòa lần thứ tư và cả ba lần trước đều bị từ chối
- **THEN** An nhận `ERROR|DRAW_LIMIT|…`, Bình không nhận `DRAW_OFFERED`

#### Scenario: Chơi lại đặt lại giới hạn
- **WHEN** hai người chơi lại sau khi An đã dùng hết lượt đề nghị
- **THEN** An đề nghị hòa được trong ván mới

### Requirement: Nước đi mới hủy đề nghị chờ
Khi có nước đi hợp lệ, đề nghị hòa đang chờ SHALL bị hủy và cả hai nhận `DRAW_CANCELLED` sau `MOVED`.

#### Scenario: Đối thủ đánh thay vì trả lời
- **WHEN** An gửi `DRAW_OFFER` rồi Bình đánh một nước hợp lệ
- **THEN** cả hai nhận `MOVED` rồi `DRAW_CANCELLED`, và `DRAW_ACCEPT` sau đó nhận `ERROR|NO_DRAW_OFFER|…`

### Requirement: Lưu lý do AGREED
CSDL SHALL chấp nhận `AGREED` trong cột `reason` của `matches` và `match_history`; CSDL đã tạo trước đó SHALL được nâng cấp khi server khởi động.

#### Scenario: CSDL cũ
- **WHEN** server khởi động với bảng có ENUM `reason` chưa có `AGREED`
- **THEN** `ensureTable` mở rộng ENUM và ván hòa thỏa thuận được lưu

### Requirement: Client LAN chạy trọn luồng cầu hòa
`GameController` SHALL: gửi `DRAW_OFFER` khi bấm "Cầu hòa" và khóa nút trong lúc chờ; mở hộp thoại Đồng ý/Từ chối khi nhận `DRAW_OFFERED` (đồng ý gửi `DRAW_ACCEPT`, từ chối hoặc đóng gửi `DRAW_DECLINE`); hiện thông báo khi nhận `DRAW_DECLINED` hoặc `DRAW_CANCELLED` và đóng hộp thoại khi bị hủy hoặc ván kết thúc mà không gửi lệnh thừa. Nút ẩn với khán giả và ván đấu máy.

#### Scenario: Đề nghị bị hủy
- **WHEN** hộp thoại đề nghị đang mở và client nhận `DRAW_CANCELLED`
- **THEN** hộp thoại đóng và client không gửi `DRAW_DECLINE`

### Requirement: Cầu hòa ván hai người trên một máy
`LocalGame` SHALL cho kết thúc ván hòa khi bên còn lại đồng ý: `agreeDraw()` đặt kết quả hòa với lý do `AGREED`, trả `true`; khi ván đã kết thúc trả `false` và không đổi gì. Số lần cầu hòa không bị giới hạn.

#### Scenario: Đồng ý
- **WHEN** ván đang diễn ra và bên còn lại đồng ý hòa
- **THEN** kết quả là hòa, lý do `AGREED`, không có người thắng

#### Scenario: Ván đã kết thúc
- **WHEN** ván đã có người thắng và gọi `agreeDraw()`
- **THEN** kết quả cũ giữ nguyên và hàm trả `false`

### Requirement: Hiển thị lý do hòa thỏa thuận
Hộp thoại kết quả và lịch sử SHALL hiện lý do `AGREED` bằng chữ ("Hai bên đã đồng ý hòa.", "Hòa thuận").

#### Scenario: Hộp thoại kết quả
- **WHEN** ván kết thúc với kết quả hòa và lý do `AGREED`
- **THEN** tiêu đề là "Hòa" và nội dung là "Hai bên đã đồng ý hòa."
