## ADDED Requirements

### Requirement: Mỗi lượt có 30 giây
Khi ván bắt đầu, sau mỗi nước đi hợp lệ và sau mỗi lần bỏ lượt, server SHALL bắt đầu đồng hồ 30 giây cho bên đang tới lượt và gửi `TURN_TIMER|symbol|30` cho cả hai người chơi và khán giả. Nước đi không hợp lệ SHALL NOT đặt lại đồng hồ.

#### Scenario: Bắt đầu ván
- **WHEN** ván bắt đầu
- **THEN** cả hai nhận `TURN_TIMER|X|30`

#### Scenario: Nước đi hợp lệ
- **WHEN** X đánh hợp lệ khi còn 10 giây
- **THEN** cả hai nhận `MOVED|…` rồi `TURN_TIMER|O|30`

#### Scenario: Nước đi không hợp lệ
- **WHEN** X đánh vào ô đã có quân khi còn 10 giây
- **THEN** X nhận `ERROR|CELL_OCCUPIED|…` và đồng hồ không đặt lại

### Requirement: Hết giờ thì bỏ lượt
Khi 30 giây trôi qua mà bên đang tới lượt chưa đánh, server SHALL giữ nguyên bàn cờ, chuyển lượt cho bên kia, gửi `TURN_SKIPPED|skipped|next|consecutive` cho cả hai và khán giả rồi gửi `TURN_TIMER|next|30`. Bỏ lượt SHALL NOT tăng số nước đi và SHALL hủy đề nghị hòa đang chờ.

#### Scenario: Hết giờ
- **WHEN** X không đánh trong 30 giây
- **THEN** cả hai nhận `TURN_SKIPPED|X|O|1` và `TURN_TIMER|O|30`, số nước vẫn là 0

#### Scenario: Hủy đề nghị hòa
- **WHEN** đang có đề nghị hòa chờ và lượt hết giờ
- **THEN** cả hai nhận `DRAW_CANCELLED`

#### Scenario: Nước đi đến sát lúc hết giờ
- **WHEN** nước đi hợp lệ được xử lý trước khi tác vụ hết giờ vào được khóa của ván
- **THEN** nước đi được chấp nhận và lượt không bị bỏ

### Requirement: Thua do bỏ lượt liên tiếp
Một bên bỏ lượt liên tiếp 3 lần (chưa đánh nước nào ở giữa) SHALL thua: cả hai nhận `GAME_OVER|<đối thủ>|TIMEOUT|`. Một nước đi hợp lệ của bên đó SHALL đặt bộ đếm của riêng bên đó về 0.

#### Scenario: Ba lần liên tiếp
- **WHEN** X bỏ lượt ba lần (xen kẽ với O bỏ lượt) mà không đánh nước nào
- **THEN** O thắng với `GAME_OVER|O|TIMEOUT|` và ván được ghi lịch sử với `reason = TIMEOUT`

#### Scenario: Đánh nước ở giữa
- **WHEN** X bỏ lượt hai lần, đánh một nước, rồi bỏ lượt tiếp
- **THEN** `TURN_SKIPPED` mới mang `consecutive = 1` và ván tiếp tục

### Requirement: Đồng hồ dừng khi ván kết thúc
Ván kết thúc bằng bất kỳ lý do nào (thắng, đầu hàng, rời, hòa, hết giờ) SHALL hủy đồng hồ; không còn `TURN_SKIPPED` hay `TURN_TIMER` nào sau `GAME_OVER`. Chơi lại SHALL đặt lại đồng hồ và bộ đếm bỏ lượt.

#### Scenario: Sau khi kết thúc
- **WHEN** ván kết thúc rồi 60 giây trôi qua
- **THEN** không có thông điệp nào gửi thêm

### Requirement: Khán giả và xem lại hiểu bỏ lượt
Danh sách nước gửi cho khán giả SHALL mã hóa lượt bỏ qua thành mục `SKIP,<symbol>`; khán giả vào giữa ván SHALL nhận `TURN_TIMER` với số giây còn lại. Client SHALL biểu diễn bỏ lượt như một bước tua không đổi bàn cờ.

#### Scenario: Khán giả vào giữa ván
- **WHEN** X đã bỏ lượt một lần rồi khán giả vào phòng
- **THEN** `SPECTATE_START` chứa `SKIP,X` và khán giả nhận `TURN_TIMER|O|<giây còn lại>`

### Requirement: Bot nhận biết bỏ lượt
Khi người chơi bỏ lượt trong ván đấu AI, bot SHALL nhận `TURN_SKIPPED` và đánh tiếp nếu tới lượt.

#### Scenario: Người bỏ lượt khi đấu bot
- **WHEN** người chơi hết giờ trong ván với bot
- **THEN** bot đặt lịch và đánh nước của nó

### Requirement: Đồng hồ ván cùng một máy
`LocalGame` SHALL áp dụng cùng luật: `skipTurn()` chuyển lượt không đổi bàn cờ, bỏ lượt liên tiếp 3 lần của một bên làm bên đó thua với lý do `TIMEOUT`, nước đi hợp lệ đặt bộ đếm bên đó về 0, ván mới đặt lại cả hai.

#### Scenario: Bỏ lượt cùng một máy
- **WHEN** X bỏ lượt
- **THEN** lượt chuyển sang O, số nước vẫn không đổi

#### Scenario: Thua do hết giờ
- **WHEN** X bỏ lượt ba lần liên tiếp
- **THEN** ván kết thúc, O thắng với lý do `TIMEOUT`
