## ADDED Requirements

### Requirement: Thu hồi về trước nước gần nhất của người yêu cầu
Khi đi lại thành công, ván SHALL trở về trạng thái ngay trước nước đánh gần nhất của người yêu cầu: thu hồi nước đó, nước đáp lại của đối thủ (nếu có) và các lượt bỏ qua nằm trong khoảng đó; lượt thuộc về người yêu cầu; đồng hồ bắt đầu lại đủ 30 giây; bộ đếm bỏ lượt liên tiếp của hai bên về 0. Cả hai người chơi và khán giả SHALL nhận `UNDONE|symbol|steps|next`, sau đó nhận `TURN_TIMER` mới.

#### Scenario: Đối thủ đã đáp lại
- **WHEN** An (X) đánh, Bình (O) đánh, An được đi lại
- **THEN** cả hai nước bị gỡ khỏi bàn, `UNDONE|X|2|X`, đến lượt An

#### Scenario: Đối thủ chưa đáp lại
- **WHEN** An (X) vừa đánh, đối thủ chưa đánh, An được đi lại
- **THEN** chỉ nước của An bị gỡ, `UNDONE|X|1|X`

#### Scenario: Có lượt bỏ qua trong khoảng thu hồi
- **WHEN** An đánh, Bình hết giờ bị bỏ lượt, An được đi lại
- **THEN** nước của An và lượt bỏ qua cùng bị thu hồi, `steps` = 2

#### Scenario: Chưa đánh nước nào
- **WHEN** người chơi chưa có nước nào gửi `UNDO_REQUEST`
- **THEN** họ nhận `ERROR|UNDO_NOTHING|…` và ván không đổi

### Requirement: Mỗi ván chỉ đi lại thành công một lần
Quyền đi lại SHALL dùng chung cho hai bên: sau một lần thành công, mọi `UNDO_REQUEST` khác trong ván đó nhận `ERROR|UNDO_USED|…`. Yêu cầu bị từ chối hoặc bị hủy SHALL NOT làm mất quyền. Chơi lại (`REMATCH`) SHALL đặt lại quyền.

#### Scenario: Đã dùng
- **WHEN** An đã đi lại thành công rồi Bình gửi `UNDO_REQUEST`
- **THEN** Bình nhận `ERROR|UNDO_USED|…`

#### Scenario: Bị từ chối vẫn còn quyền
- **WHEN** An xin đi lại, Bình từ chối, rồi An xin lại và Bình đồng ý
- **THEN** lần thứ hai thành công

#### Scenario: Chơi lại
- **WHEN** hai bên chơi lại sau một ván đã đi lại
- **THEN** ván mới cho phép đi lại một lần nữa

### Requirement: Ván hai người qua LAN cần đối thủ đồng ý
Trong ván đang diễn ra, `UNDO_REQUEST` SHALL gửi `UNDO_REQUESTED|tênNgườiXin` cho đối thủ (người xin không nhận gì). `UNDO_ACCEPT` SHALL thực hiện đi lại; `UNDO_DECLINE` SHALL gửi `UNDO_DECLINED|tênNgườiTừChối` cho người xin và ván tiếp tục. Người xin SHALL NOT tự đồng ý. Ván đã kết thúc SHALL từ chối bằng `ERROR|UNDO_NOT_ALLOWED|…`.

#### Scenario: Đồng ý
- **WHEN** An gửi `UNDO_REQUEST`, Bình gửi `UNDO_ACCEPT`
- **THEN** ván được thu hồi và cả hai nhận `UNDONE`

#### Scenario: Từ chối
- **WHEN** An gửi `UNDO_REQUEST`, Bình gửi `UNDO_DECLINE`
- **THEN** An nhận `UNDO_DECLINED|binh`, ván không đổi

#### Scenario: Không có yêu cầu để trả lời
- **WHEN** người chơi gửi `UNDO_ACCEPT` hoặc `UNDO_DECLINE` khi không có yêu cầu của đối thủ
- **THEN** họ nhận `ERROR|NO_UNDO_REQUEST|…`

#### Scenario: Sau khi ván kết thúc
- **WHEN** ván LAN đã có kết quả và người chơi gửi `UNDO_REQUEST`
- **THEN** họ nhận `ERROR|UNDO_NOT_ALLOWED|…`

### Requirement: Một yêu cầu chờ, dùng chung với cầu hòa
Tại một thời điểm chỉ có một yêu cầu đang chờ (đi lại hoặc cầu hòa). `UNDO_REQUEST` khi đang có yêu cầu chờ SHALL nhận `ERROR|UNDO_PENDING|…`; `DRAW_OFFER` khi đang có yêu cầu đi lại chờ SHALL nhận `ERROR|DRAW_PENDING|…`. Đồng hồ SHALL tiếp tục chạy khi chờ. Nước đi mới hoặc lượt bỏ qua SHALL hủy yêu cầu đi lại chờ và gửi `UNDO_CANCELLED` cho cả hai người chơi; ván kết thúc SHALL xóa yêu cầu.

#### Scenario: Yêu cầu chồng nhau
- **WHEN** An xin đi lại, rồi Bình gửi `DRAW_OFFER` trước khi trả lời
- **THEN** Bình nhận `ERROR|DRAW_PENDING|…`

#### Scenario: Nước mới hủy yêu cầu
- **WHEN** An xin đi lại, Bình đánh một nước
- **THEN** cả hai nhận `UNDO_CANCELLED` và `UNDO_ACCEPT` sau đó nhận `ERROR|NO_UNDO_REQUEST|…`

### Requirement: Đấu AI đi lại ngay
Trong ván đang diễn ra với bot, `UNDO_REQUEST` của người chơi SHALL thực hiện đi lại ngay, không cần xin phép; khách đang đấu AI SHALL được gửi lệnh này.

#### Scenario: Đi lại khi đang chơi
- **WHEN** người chơi đánh X, bot đánh O, người chơi gửi `UNDO_REQUEST`
- **THEN** hai nước bị gỡ, `UNDONE|X|2|X`, đến lượt người chơi

#### Scenario: Khách
- **WHEN** khách đang đấu AI gửi `UNDO_REQUEST` sau khi đã đánh
- **THEN** đi lại thành công như người đã đăng nhập

### Requirement: Đi lại sau khi thua bot bằng 5 quân
Sau khi ván đấu AI kết thúc, `UNDO_REQUEST` SHALL chỉ được chấp nhận khi bot thắng bằng `FIVE` và còn quyền đi lại; khi đó ván mở lại (kết quả bị hủy, phòng về `PLAYING`). Mọi trường hợp kết thúc khác (người chơi thắng, hòa, đầu hàng, hết giờ, rời ván) SHALL nhận `ERROR|UNDO_NOT_ALLOWED|…`.

#### Scenario: Thua bot bằng 5 quân
- **WHEN** bot thắng bằng 5 quân rồi người chơi gửi `UNDO_REQUEST`
- **THEN** ván mở lại ngay trước nước gần nhất của người chơi, người chơi có 30 giây mới

#### Scenario: Người chơi đầu hàng
- **WHEN** người chơi đầu hàng bot rồi gửi `UNDO_REQUEST`
- **THEN** họ nhận `ERROR|UNDO_NOT_ALLOWED|…`

#### Scenario: Đã dùng quyền trước đó
- **WHEN** người chơi đã đi lại trong ván rồi lại thua bot bằng 5 quân và gửi `UNDO_REQUEST`
- **THEN** họ nhận `ERROR|UNDO_USED|…`

### Requirement: Bot không đánh nước tính từ trước khi đi lại
`GameSession` SHALL tăng số phiên bản mỗi lần đi lại. Nước bot tính xong SHALL chỉ được áp dụng nếu phiên bản lúc lấy bản sao bàn cờ còn khớp.

#### Scenario: Đi lại trong lúc bot đang tính
- **WHEN** người chơi đi lại trong lúc bot đang tính nước, sau đó bot tính xong
- **THEN** nước đó bị bỏ, bàn cờ không có quân nào của bot từ kết quả cũ

### Requirement: Hoãn ghi lịch sử khi thua bot bằng 5 quân còn quyền đi lại
Khi bot thắng bằng `FIVE` và người chơi (đã đăng nhập) còn quyền đi lại, kết quả SHALL được hiển thị nhưng chưa ghi lịch sử. Kết quả SHALL được chốt đúng một lần khi người chơi rời ván: `BACK_TO_LOBBY`, `REMATCH`, mất kết nối, hoặc server tắt có kiểm soát. Nếu người chơi đã dùng quyền đi lại từ trước thì SHALL ghi ngay. Đi lại thành công SHALL hủy kết quả chờ chốt.

#### Scenario: Chưa ghi khi vừa thua
- **WHEN** bot thắng bằng 5 quân, người chơi còn quyền đi lại
- **THEN** người chơi nhận `GAME_OVER` và chưa có bản ghi trận nào

#### Scenario: Chốt khi rời ván
- **WHEN** sau đó người chơi gửi `BACK_TO_LOBBY`, hoặc `REMATCH`, hoặc mất kết nối
- **THEN** có đúng một bản ghi trận cho ván đó

#### Scenario: Đi lại rồi thắng
- **WHEN** người chơi đi lại sau khi thua rồi thắng bot
- **THEN** chỉ có bản ghi của kết quả cuối cùng (thắng), không có bản ghi thua

#### Scenario: Ghi ngay khi đã hết quyền
- **WHEN** người chơi đã đi lại trước đó rồi thua bot bằng 5 quân
- **THEN** bản ghi được ghi ngay lúc kết thúc

### Requirement: Khán giả thấy đi lại
Khán giả SHALL nhận `UNDONE` và danh sách nước trong `SPECTATE_START` SHALL phản ánh lịch sử sau khi thu hồi.

#### Scenario: Khán giả vào sau khi đi lại
- **WHEN** ván đã đi lại rồi khán giả vào phòng
- **THEN** danh sách nước chỉ gồm các nước còn lại

### Requirement: Client hiển thị và gỡ nước
Client SHALL có nút "Đi lại" ở màn hình ván, chỉ bật khi đủ điều kiện (ván đang diễn ra và mình đã đánh ít nhất một nước, chưa dùng quyền, không có yêu cầu của mình đang chờ; hoặc vừa thua bot bằng 5 quân khi còn quyền), và hộp thoại kết quả SHALL có nút "Đi lại" trong trường hợp thứ hai. Nhận `UNDONE` thì `GameModel` SHALL gỡ đúng `steps` mục, dựng lại bàn, xóa kết quả và đóng hộp thoại kết quả/yêu cầu đang mở. Khán giả SHALL không có nút nhưng vẫn cập nhật bàn cờ.

#### Scenario: Đối thủ xin đi lại
- **WHEN** client nhận `UNDO_REQUESTED|an`
- **THEN** hiện hộp thoại Đồng ý/Từ chối; đóng bằng code (bị hủy, ván kết thúc) không gửi lệnh thừa

#### Scenario: Gỡ nước trong model
- **WHEN** `GameModel` đã có 4 mục và nhận `applyUndo(2, X)`
- **THEN** còn 2 mục, bàn dựng lại từ 2 mục đó, `outcome` null, lượt là X

### Requirement: Ván hai người trên một máy đi lại ngay
`LocalGame.undo()` SHALL thu hồi nước đánh gần nhất cùng các lượt bỏ qua sau nó, trả lượt cho bên đã đánh nước đó, tối đa một lần mỗi ván, chỉ khi ván đang diễn ra. Ván mới SHALL đặt lại quyền.

#### Scenario: Đi lại một lần
- **WHEN** X đánh, O đánh, người dùng đi lại
- **THEN** nước của O bị gỡ, đến lượt O, và lần đi lại thứ hai trong ván trả về false

#### Scenario: Ván đã kết thúc
- **WHEN** ván đã có người thắng
- **THEN** đi lại trả về false và kết quả giữ nguyên
