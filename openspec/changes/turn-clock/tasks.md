## 1. Dùng chung (cả hai bản `caro/common`)

- [x] 1.1 `EndReason.TIMEOUT`
- [x] 1.2 `Command`: `TURN_TIMER`, `TURN_SKIPPED` (sau `QUIT`)

## 2. Server

- [x] 2.1 `TurnClock` (interface + `system()`)
- [x] 2.2 `GameMessages`: `turnTimer`, `turnSkipped`
- [x] 2.3 `GameSession`: đồng hồ, bỏ lượt, thua 3 lần, `SKIP` trong danh sách nước, đồng bộ cho khán giả
- [x] 2.4 `GameSessionFactory` bật đồng hồ thật; `BotPlayer` nhận `TURN_SKIPPED`
- [x] 2.5 CSDL: `TIMEOUT` trong `schema.sql`, `MatchDao`/`HistoryDao`
- [x] 2.6 Test `TurnClockTest` (đồng hồ giả)

## 3. Client

- [x] 3.1 `TurnCountdown`, `GameModel.applySkip` + tua lại, test
- [x] 3.2 `LocalGame.skipTurn`, test
- [x] 3.3 `GameController` + `game.fxml`: nhãn đếm ngược, `TURN_TIMER`, `TURN_SKIPPED`, khán giả `SKIP`
- [x] 3.4 `LocalGameController` + `local-game.fxml`
- [x] 3.5 `ResultDialog`, `HistoryItem` hiển thị `TIMEOUT`

## 4. Tài liệu và kiểm tra

- [x] 4.1 Cập nhật `docs/02`, `docs/03`, `docs/04`
- [x] 4.2 `mvn clean test` cả hai project
