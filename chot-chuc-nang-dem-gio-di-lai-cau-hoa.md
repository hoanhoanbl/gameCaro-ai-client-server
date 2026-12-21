# Tổng hợp chức năng đếm giờ, đi lại và cầu hòa

**Trạng thái:** Đã chỉnh theo phân tích khả thi, chờ người dùng xem xét lần cuối trước khi triển khai. Tài liệu này chưa đồng nghĩa với việc chức năng đã được cài đặt.

Các mục đánh dấu **(đề xuất)** là giá trị mới thêm sau phân tích, cần người dùng xác nhận hoặc đổi con số.

## 0. Các chế độ chơi

| Chế độ | Nơi xử lý | Ghi lịch sử |
| --- | --- | --- |
| **Đấu AI** | Server (`GameSession` + `BotPlayer`) | Có (trừ khách) |
| **Hai người qua LAN** | Server (`GameSession`) | Có |
| **Hai người cùng một máy** | Hoàn toàn tại client (`LocalGame`, offline) | Không ghi |

- "Hai người cùng một máy" là `LocalGame`: một cửa sổ, một `GameModel`, không gửi gì lên server. Không còn khái niệm "hai client cùng máy": nếu hai client kết nối server (kể cả qua localhost) thì đó là ván LAN và theo quy tắc LAN.
- Không phân biệt loại ván bằng địa chỉ IP.

## 1. Đồng hồ mỗi lượt

- Áp dụng cho cả ba chế độ.
- Mỗi lượt có **30 giây**, chưa thêm tùy chọn tắt đồng hồ hoặc chế độ luyện tập.
- Hết giờ thì **bỏ lượt**, giữ nguyên bàn cờ; bên tiếp theo có đủ 30 giây.
- Đánh hợp lệ thì chuyển lượt và bắt đầu đồng hồ mới. Bấm ô không hợp lệ không được đặt lại thời gian.
- Với ván qua server, server quyết định hết giờ; client chỉ hiển thị đếm ngược. Server gửi **số giây còn lại** (không gửi mốc thời gian tuyệt đối, vì đồng hồ các máy có thể lệch nhau). Ván cùng một máy xử lý tại client.
- Đồng hồ phải được hủy khi ván kết thúc, rời phòng hoặc mất kết nối.
- **Đã cài đặt** trong change `openspec/changes/turn-clock`. Thông điệp mới: `TURN_TIMER|symbol|giây`, `TURN_SKIPPED|skipped|next|liênTiếp`; lượt bỏ qua mã hóa `SKIP,X` trong danh sách nước của khán giả.

### Chống treo máy (đề xuất)

- Bỏ lượt **liên tiếp 3 lần** (cùng một bên, chưa đánh nước nào ở giữa) thì bên đó **thua**, lý do kết thúc mới `TIMEOUT`.
- Lý do: nếu chỉ bỏ lượt thì người treo máy không bao giờ thua, đối thủ bị buộc đánh liên tiếp, và khi cả hai cùng treo thì phòng kẹt vĩnh viễn.
- Bên có nước đi hợp lệ thì bộ đếm bỏ lượt liên tiếp của bên đó về 0.

### Ghi nhận bỏ lượt

- Bỏ lượt là một **sự kiện riêng** trong diễn biến ván, không phải một nước đi. Danh sách nước dùng cho xem lại và khán giả không còn giả định hai bên đánh xen kẽ.
- Xem lại, khán giả vào giữa ván và mã hóa danh sách nước đều phải biểu diễn được sự kiện bỏ lượt.
- Số nước đi lưu trong lịch sử chỉ tính nước đánh thật, **không tính** lượt bỏ qua.
- Với ván đấu AI: khi người chơi bỏ lượt, bot phải được báo (thông điệp mới, ví dụ `TURN_SKIPPED`) để đánh tiếp. Hiện bot chỉ phản ứng với `MOVED` và `GAME_START`.

## 2. Chức năng đi lại

- **Mỗi ván chỉ được đi lại thành công một lần, tính chung cho cả hai bên.** Quyền này được đặt lại khi bắt đầu ván mới (kể cả chơi lại đổi bên).
- Quy tắc thu hồi: đưa ván về **trạng thái ngay trước nước gần nhất của người yêu cầu**.
  - Nếu đối thủ đã đáp lại bằng một nước thì thu hồi cả hai nước.
  - Nếu người yêu cầu vừa đánh và đối thủ chưa đánh thì chỉ thu hồi nước đó.
  - Lượt bỏ qua nằm trong khoảng thu hồi thì được thu hồi cùng.
  - Người yêu cầu chưa đánh nước nào thì không đi lại được.
- Sau khi thu hồi: phục hồi bàn cờ và lượt đi tương ứng, bắt đầu lại **30 giây**, bộ đếm bỏ lượt liên tiếp về 0.
- Yêu cầu bị từ chối hoặc bị hủy không làm mất quyền đi lại.

| Chế độ | Khi ván đang diễn ra | Sau khi ván kết thúc |
| --- | --- | --- |
| Đấu AI | Đi lại ngay, không cần xin phép | **Chỉ được đi lại khi bot thắng bằng 5 quân (`FIVE`)**, nếu còn quyền |
| Hai người cùng một máy | Đi lại ngay, không cần xin phép | Không được đi lại |
| Hai người qua LAN | Đối thủ đồng ý mới đi lại | Không được đi lại |

### Ví dụ khi đấu AI

1. Người chơi đánh X.
2. Bot đánh O và thắng.
3. Người chơi bấm **Đi lại**.
4. Xóa hai nước vừa rồi, bỏ trạng thái thua và trả lượt cho người chơi với 30 giây mới.

- Nếu người chơi thắng, ván hòa, người chơi đầu hàng hoặc thua do hết giờ thì không áp dụng ngoại lệ đi lại sau khi kết thúc.
- Việc đi lại sau khi thua bot chỉ áp dụng cho **ván vừa chơi đang còn mở**, chưa rời ván hoặc bắt đầu ván mới; không mở lại trận từ lịch sử.
- Khách (chưa đăng nhập) đang đấu AI cũng được đi lại như người đã đăng nhập.

## 3. Xử lý yêu cầu trong ván

- Mỗi thời điểm chỉ có một yêu cầu đang chờ xử lý (đi lại hoặc cầu hòa).
- Trong lúc chờ đối thủ đồng ý đi lại hoặc cầu hòa, **đồng hồ vẫn chạy**.
- Có nước đi mới, hết lượt hoặc ván kết thúc thì yêu cầu đang chờ bị hủy. Nếu việc hết giờ và việc đồng ý xảy ra gần nhau, server xử lý theo thứ tự nhận được, trong cùng một khóa của ván.
- **Bot và đi lại:** sau khi đi lại, kết quả tính nước cũ của bot phải bị bỏ. `GameSession` giữ một số phiên bản, tăng mỗi lần đi lại; bot ghi nhận số phiên bản lúc lấy bản sao bàn cờ và nước tính xong chỉ được áp dụng nếu phiên bản vẫn khớp.
- Với các ván kết nối server, server quyết định việc đi lại, hết giờ và thông báo trạng thái cho các client (kể cả khán giả).
- Cơ chế yêu cầu/đồng ý/từ chối viết **dùng chung** cho đi lại và cầu hòa.

## 4. Hòa theo thỏa thuận

- Áp dụng cho hai người chơi: cùng một máy và LAN.
- Một bên đề nghị, bên còn lại đồng ý thì kết thúc hòa. Ván cùng một máy dùng hộp thoại xác nhận cho bên còn lại.
- Chỉ được cầu hòa khi ván đang diễn ra.
- **Chưa hỗ trợ cầu hòa với bot.**
- Lý do kết thúc mới `AGREED` để không nhầm với hòa do bàn đầy (`FULL`).
- Mỗi bên tối đa 3 lần cầu hòa mỗi ván (tính cả đề nghị bị từ chối hoặc bị hủy), tránh bị spam. Ván cùng một máy không giới hạn vì không phân biệt được ai bấm.
- Nước đi mới hủy đề nghị đang chờ; chơi lại đặt lại bộ đếm.
- **Đã cài đặt** trong change `openspec/changes/draw-offer`.

## 5. Chốt kết quả và lưu lịch sử

**Quy tắc chung:** khi ván kết thúc thì ghi lịch sử ngay như hiện nay. Ván cùng một máy không ghi lịch sử.

**Ngoại lệ duy nhất** là ván đấu AI mà bot thắng bằng `FIVE` khi người chơi còn quyền đi lại, vì kết quả này có thể bị hủy:

- Hiển thị kết quả nhưng **chưa ghi** vào lịch sử.
- Chốt và lưu khi người chơi **rời ván**. Nếu người chơi đã dùng hết quyền đi lại trước đó thì ghi ngay như quy tắc chung.
- Các cách "rời ván" đều phải chốt kết quả:
  - Bấm thoát về sảnh (`BACK_TO_LOBBY`).
  - Bấm **Chơi lại** hoặc **Chơi ván mới** (chốt kết quả cũ trước khi bắt đầu ván mới).
  - Đóng ứng dụng hoặc mất kết nối: server phải chốt, kể cả khi ván đã kết thúc (hiện đường này bỏ qua ván đã kết thúc).
  - Server tắt có kiểm soát: chốt các kết quả còn chờ.
- Mỗi ván chỉ ghi kết quả **một lần**: dùng cờ "đã ghi" trong phiên ván, đặt lại khi bắt đầu ván mới.
- Nếu đi lại sau khi thua bot, kết quả thua vừa hiển thị bị hủy; kết quả được lưu sẽ là kết quả cuối cùng khi rời ván.
- Chấp nhận đánh đổi: nếu server sập khi kết quả còn chờ chốt thì kết quả đó mất.

## 6. Thay đổi về dữ liệu và giao thức

- Thêm lý do kết thúc `TIMEOUT` và `AGREED` vào `EndReason`. Cột ENUM `reason` của bảng `matches` và `match_history` trong `schema.sql` phải mở rộng; CSDL đã tạo từ trước cần chạy `ALTER TABLE` vì schema chỉ chạy lần đầu.
- Thêm lệnh mới cho: đi lại (yêu cầu/đồng ý/từ chối/đã thực hiện), cầu hòa (đề nghị/đồng ý/từ chối), hết giờ bỏ lượt và đồng bộ đếm ngược.
  - `Command` có hai bản sao giống hệt ở client và server: phải sửa cả hai.
  - Lệnh client → server phải khai báo **trước** `QUIT` trong enum, vì `Permissions.CLIENT_COMMANDS` là khoảng từ `REGISTER` đến `QUIT`.
  - Thêm lệnh đi lại vào danh sách được phép của khách đang đấu AI (`GUEST_IN_GAME_ALLOWED`).
- Cập nhật `docs/03-giao-thuc.md`.

## 7. Hướng triển khai đã thống nhất

Tách thành ba change (theo cách dùng OpenSpec của dự án):

1. **Cầu hòa**, kèm cơ chế yêu cầu/đồng ý/từ chối dùng chung. Thêm `AGREED`.
2. **Đồng hồ và bỏ lượt:** timer phía server (inject scheduler/clock để test), đếm ngược phía client, thua do bỏ lượt liên tiếp, bot nhận `TURN_SKIPPED`, xem lại và khán giả hiểu sự kiện bỏ lượt.
3. **Đi lại:**
   - Trước: ván cùng một máy (`LocalGame`) và PvP LAN.
   - Sau: đi lại khi đang đấu AI và đi lại sau khi thua bot, kèm phiên bản chống bot đánh nước cũ và hoãn ghi lịch sử ở mục 5.
   - Giao diện: nút **Đi lại** trong màn hình ván và trong hộp thoại kết quả; `GameModel` thêm khả năng gỡ nước và xóa kết quả.

Tận dụng cấu trúc hiện có: `GameSession` quản lý ván LAN/bot; `LocalGame` quản lý ván hai người trên cùng một máy offline.
