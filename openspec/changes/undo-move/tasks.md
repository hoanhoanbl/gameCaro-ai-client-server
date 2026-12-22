## 1. Dùng chung (cả hai bản `caro/common`)

- [x] 1.1 `Command`: `UNDO_REQUEST`, `UNDO_ACCEPT`, `UNDO_DECLINE` (trước `QUIT`); `UNDO_REQUESTED`, `UNDO_DECLINED`, `UNDO_CANCELLED`, `UNDONE` (sau)

## 2. Server

- [x] 2.1 `GameMessages`: `undoRequested`, `undoDeclined`, `undoCancelled`, `undone`
- [x] 2.2 `GameSession`: `handleUndoRequest/Accept/Decline`, thu hồi, hủy yêu cầu khi có nước/bỏ lượt, phiên bản, `handleMove` có kiểm tra phiên bản, đặt lại khi chơi lại
- [x] 2.3 `GameSession`: hoãn ghi lịch sử (`EndedGame`, `deferred`, `commitDeferred`), chốt khi `handleRematch`/`handleDisconnect`
- [x] 2.4 `GameCommandController`: ba lệnh mới, đưa phòng về `PLAYING` khi mở lại ván; chốt kết quả trong `BACK_TO_LOBBY`
- [x] 2.5 `BotPlayer` kiểm tra phiên bản; `RoomManager.onDisconnect` gọi cả ván đã kết thúc, `commitPendingResults()`; `CaroServer` shutdown hook; `Permissions` cho khách
- [x] 2.6 Test `UndoTest` (và sửa test cũ nếu bị ảnh hưởng)

## 3. Client

- [x] 3.1 `GameModel.applyUndo`, `hasMoveBy`; `LocalGame.undo`; test
- [x] 3.2 `UndoRequestDialog`, `ResultDialog` (`Choice.UNDO`, trả về `Dialog`)
- [x] 3.3 `GameController` + `game.fxml`: nút Đi lại, bốn thông điệp mới, `canUndo`
- [x] 3.4 `LocalGameController` + `local-game.fxml`: nút Đi lại
- [x] 3.5 Test client

## 4. Tài liệu và kiểm tra

- [x] 4.1 Cập nhật `docs/02`, `docs/03`
- [x] 4.2 `mvn clean test` cả hai project
