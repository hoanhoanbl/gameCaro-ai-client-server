## 1. Dùng chung (cả hai bản `caro/common`)

- [x] 1.1 `EndReason.AGREED`, `GameResult.agreedDraw()`
- [x] 1.2 `Command`: `DRAW_OFFER`, `DRAW_ACCEPT`, `DRAW_DECLINE` (trước `QUIT`); `DRAW_OFFERED`, `DRAW_DECLINED`, `DRAW_CANCELLED` (sau)

## 2. Server

- [x] 2.1 `GameMessages`: `drawOffered`, `drawDeclined`, `drawCancelled`
- [x] 2.2 `GameSession`: `handleDrawOffer/Accept/Decline`, hủy khi có nước đi, đặt lại khi chơi lại
- [x] 2.3 `GameCommandController`: ba lệnh mới
- [x] 2.4 CSDL: `AGREED` trong `schema.sql`, `MatchDao`/`HistoryDao` (tạo bảng + `ALTER`)
- [x] 2.5 Test `DrawOfferTest`

## 3. Client

- [x] 3.1 `DrawOfferDialog`, `ResultDialog` và `HistoryItem` hiển thị `AGREED`
- [x] 3.2 `LocalGame.agreeDraw`, `LocalGameController` + `local-game.fxml`
- [x] 3.3 `GameController` + `game.fxml`
- [x] 3.4 Test client

## 4. Tài liệu và kiểm tra

- [x] 4.1 Cập nhật `docs/02`, `docs/03`, `docs/04`
- [x] 4.2 `mvn clean test` cả hai project
