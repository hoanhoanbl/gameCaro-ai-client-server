# Thiết kế AI (mục 11.5)

> Bộ tài liệu dự án Caro · [Mục lục](README.md)

## 11.5 Gợi ý thiết kế AI (FE-16, FE-17)

- **Ô ứng viên:** chỉ xét ô trống cách quân đã đánh ≤ 2 ô. Bàn trống thì đánh ô giữa (7,7).
- **Hàm đánh giá:** quét 4 hướng, đếm chuỗi quân cùng màu và số đầu mở:

| Mẫu | Điểm (tham khảo) |
|---|---|
| 5 quân | 1 000 000 |
| 4 quân, hai đầu mở | 100 000 |
| 4 quân, một đầu mở | 10 000 |
| 3 quân, hai đầu mở | 10 000 |
| 3 quân, một đầu mở | 1 000 |
| 2 quân, hai đầu mở | 500 |
| 2 quân, một đầu mở | 50 |

  - **Đoạn chết:** chỉ chấm quân nằm trong đoạn (dãy ô gồm quân cùng màu và ô trống, giới hạn bởi quân đối thủ hoặc biên) dài từ 5 ô trở lên. Ví dụ `O _ X X _ O` được 0 điểm.
  - **Thế gãy một ô:** hai chuỗi cách nhau đúng một ô trống, mỗi chuỗi dưới 4 quân, được gộp thành một thế. Tổng từ 4 quân trở lên (`XX_XX`, `X_XXX`, `XX_XXX`) chấm như bốn một đầu, vì lấp ô trống là thắng. Tổng 3 quân (`X_XX`) chấm như ba, mở hay một đầu tùy hai đầu ngoài. Gặp `X_X_X` thì gộp tham lam từ trái sang.
  - **Thế đôi:** đe dọa gồm bốn (liền hoặc gãy) và ba mở. Một bên có từ 2 đe dọa trở lên mà chưa có bốn mở thì được cộng thêm 100 000.

  Điểm thế cờ = điểm của bot − (hệ số 1,2 × điểm của người). Hệ số > 1 để bot ưu tiên phòng thủ. Hàm đánh giá biết **bên tới lượt**, các luật xét theo thứ tự:
  1. Bên nào đã có 5 quân → ±1 000 000 cho bên đó.
  2. Bên tới lượt có bốn → bên đó thắng ở nước kế: ±1 000 000.
  3. Bên còn lại có bốn mở hoặc từ hai bốn → bên tới lượt chặn không xuể: ±1 000 000.
  4. Bên tới lượt có ba mở và bên kia không có bốn → cộng 100 000 cho bên tới lượt.
  5. Còn lại dùng công thức trên.
- **Độ khó:** mức 1 = độ sâu 1 + chọn ngẫu nhiên trong top 3; mức 2 = độ sâu 2; mức 3 = độ sâu 4 (chốt theo kết quả đo FE-25, xem mục "Số liệu đo" bên dưới).
- **Trước khi tìm kiếm:** nếu có nước thắng ngay thì đánh; nếu đối thủ có nước thắng ngay thì chặn.

## Số liệu đo bot (4.H.1, FE-25)

Công cụ đo: `CaroServerProject/src/test/java/caro/server/model/bot/BotBenchmark.java` (chạy bằng `main`, không phải test JUnit). Chạy lại:

```bash
cd CaroServerProject
mvn -q test-compile
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "target/classes;target/test-classes" caro.server.model.bot.BotBenchmark
```

Thế cờ sinh từ seed cố định nên chạy lại cho cùng thế cờ; thời gian vẫn dao động theo máy và tải nền, nên cần đo lại trên máy dùng để chạy báo cáo. Số mẫu nhỏ (8 thế mỗi giai đoạn, 3 thế cho Minimax thuần), đọc trung vị và p95 thay vì chỉ trung bình.

### Môi trường

- Java 23.0.1, Windows 11 amd64, 12 luồng CPU
- Mỗi giai đoạn 8 thế cờ tự chơi (mức 1, seed cố định); đã khởi động JIT trước khi đo

### 1. Thời gian tính nước `AIEngine.bestMove` theo độ sâu (ms)

| Giai đoạn | Độ sâu | Số mẫu | Trung bình | Trung vị | p95 | Lớn nhất |
|---|---|---|---|---|---|---|
| Đầu ván (10 quân) | 1 | 8 | 0.6 | 0.6 | 1.2 | 1.2 |
| Đầu ván (10 quân) | 2 | 8 | 3.2 | 3.3 | 5.5 | 5.5 |
| Đầu ván (10 quân) | 3 | 8 | 33.4 | 39.4 | 56.0 | 56.0 |
| Đầu ván (10 quân) | 4 | 8 | 236.7 | 207.5 | 454.8 | 454.8 |
| Giữa ván (20 quân) | 1 | 8 | 0.9 | 1.0 | 2.2 | 2.2 |
| Giữa ván (20 quân) | 2 | 8 | 3.8 | 4.6 | 7.1 | 7.1 |
| Giữa ván (20 quân) | 3 | 8 | 82.1 | 112.7 | 147.8 | 147.8 |
| Giữa ván (20 quân) | 4 | 8 | 599.1 | 573.5 | 1883.6 | 1883.6 |
| Cuối ván (30 quân) | 1 | 8 | 2.3 | 1.6 | 5.7 | 5.7 |
| Cuối ván (30 quân) | 2 | 8 | 11.6 | 12.0 | 21.7 | 21.7 |
| Cuối ván (30 quân) | 3 | 8 | 288.5 | 169.6 | 1080.4 | 1080.4 |
| Cuối ván (30 quân) | 4 | 8 | 952.4 | 869.2 | 2022.9 | 2022.9 |

### 2. Alpha-Beta so với Minimax thuần (trung bình, ms)

| Giai đoạn | Độ sâu | Số mẫu | Minimax thuần | Alpha-Beta | Tăng tốc |
|---|---|---|---|---|---|
| Đầu ván (10 quân) | 2 | 3 | 36.1 | 3.9 | 9.3× |
| Đầu ván (10 quân) | 3 | 3 | 2585.1 | 47.6 | 54.3× |
| Giữa ván (20 quân) | 2 | 3 | 113.5 | 5.3 | 21.4× |
| Giữa ván (20 quân) | 3 | 3 | 8667.4 | 58.3 | 148.6× |
| Cuối ván (30 quân) | 2 | 3 | 82.0 | 5.1 | 16.0× |
| Cuối ván (30 quân) | 3 | 3 | 10683.2 | 83.3 | 128.2× |

### 3. Độ trễ nước đi đầu-cuối của bot theo mức (ms)

Từ lúc người đánh (`GameSession.handleMove`) tới lúc người nhận `MOVED` của bot, qua `GameSession` + `BotPlayer` + `BotExecutor`. Người chơi X đánh bằng mức 1 ngẫu nhiên.

| Mức | Độ sâu | Số nước | Trung bình | Trung vị | p95 | Lớn nhất |
|---|---|---|---|---|---|---|
| 1 | 1 | 53 | 0.8 | 0.7 | 1.9 | 2.1 |
| 2 | 2 | 47 | 4.2 | 3.0 | 11.1 | 12.8 |
| 3 | 4 | 56 | 439.0 | 156.4 | 1749.0 | 3444.6 |

### Nhận xét

- Alpha-Beta kèm sắp xếp nước nhanh hơn Minimax thuần khoảng 9–21 lần ở độ sâu 2 và 54–149 lần ở độ sâu 3; độ sâu 3 của Minimax thuần mất 2,6–10,7 s mỗi nước nên không dùng được, còn Alpha-Beta trên cùng 3 thế đó dưới 0,1 s (trên 8 thế của bảng 1: trung bình tới 0,29 s, lớn nhất 1,1 s ở cuối ván).
- Mỗi độ sâu thêm một tầng làm thời gian tăng khoảng 3–25 lần. Độ sâu 4 có trung vị 0,2–0,9 s và lớn nhất khoảng 2 s trên thế cờ đo; độ trễ đầu-cuối của mức 3 có trung bình 0,44 s, p95 1,7 s, lớn nhất 3,4 s.
- Mức 1 và 2 trả lời gần như tức thì (trung bình dưới 5 ms), nên với người chơi không có độ trễ đáng kể.
- Kết luận: giữ **mức 3 = độ sâu 4**. Nếu cần mọi nước dưới 2 s ở máy yếu hơn, hạ mức 3 xuống độ sâu 3 (lớn nhất khoảng 1,1 s trên thế cờ đo) bằng cách sửa `AIEngine.depthFor`.
