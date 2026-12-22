package caro.server.controller;

import caro.common.protocol.Command;
import caro.common.protocol.Message;
import caro.server.messages.ErrorMessages;
import caro.server.messages.HistoryMessages;
import caro.server.model.dao.HistoryDao;
import caro.server.model.dao.HistoryDao.HistoryEntry;
import caro.server.model.dao.MatchDao;
import caro.server.model.dao.MatchDao.PlayerStats;
import caro.server.model.dao.PlayerDao;
import caro.server.model.dao.PlayerDao.PlayerRecord;
import caro.server.model.player.RemotePlayer;

import java.sql.SQLException;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Controller xử lý xem và xóa lịch sử đấu cá nhân: {@code LIST_HISTORY}, {@code DELETE_HISTORY}.
 */
public class HistoryCommandController implements CommandController {
    private static final Set<Command> COMMANDS = EnumSet.of(
            Command.LIST_HISTORY,
            Command.DELETE_HISTORY,
            Command.GET_STATS
    );

    private final PlayerDao playerDao;
    private final HistoryDao historyDao;
    private final MatchDao matchDao;

    public HistoryCommandController(PlayerDao playerDao, HistoryDao historyDao) {
        this(playerDao, historyDao, null);
    }

    public HistoryCommandController(PlayerDao playerDao, HistoryDao historyDao, MatchDao matchDao) {
        this.playerDao = Objects.requireNonNull(playerDao, "playerDao");
        this.historyDao = Objects.requireNonNull(historyDao, "historyDao");
        this.matchDao = matchDao;
    }

    @Override
    public Set<Command> commands() {
        return COMMANDS;
    }

    @Override
    public void handle(RemotePlayer from, Message msg) {
        switch (Command.valueOf(msg.command())) {
            case LIST_HISTORY -> listHistory(from);
            case DELETE_HISTORY -> deleteHistory(from, msg);
            case GET_STATS -> getStats(from);
            default -> from.send(ErrorMessages.error("BAD_MESSAGE", "Lệnh chưa được hỗ trợ: " + msg.command()));
        }
    }

    private void getStats(RemotePlayer from) {
        if (matchDao == null || from.isGuest()) {
            from.send(HistoryMessages.statsUpdated(0, 0, 0));
            return;
        }
        try {
            Optional<PlayerRecord> meOpt = playerDao.findByUsername(from.getName());
            if (meOpt.isEmpty()) {
                from.send(HistoryMessages.statsUpdated(0, 0, 0));
                return;
            }
            PlayerStats stats = matchDao.getStats(meOpt.get().id());
            from.send(HistoryMessages.statsUpdated(stats.wins(), stats.losses(), stats.draws()));
        } catch (SQLException e) {
            System.out.println("[DB] Lỗi GET_STATS: " + e.getMessage());
        }
    }

    private void listHistory(RemotePlayer from) {
        try {
            Optional<PlayerRecord> meOpt = playerDao.findByUsername(from.getName());
            if (meOpt.isEmpty()) {
                from.send(HistoryMessages.historyList(""));
                return;
            }
            sendHistoryList(from, meOpt.get().id());
        } catch (SQLException e) {
            System.out.println("[DB] Lỗi LIST_HISTORY: " + e.getMessage());
            from.send(ErrorMessages.error("DB_UNAVAILABLE", "Không thể tải lịch sử đấu từ CSDL"));
        }
    }

    private void deleteHistory(RemotePlayer from, Message msg) {
        if (msg.argCount() != 1 || msg.arg(0).trim().isEmpty()) {
            from.send(ErrorMessages.error("BAD_MESSAGE", "DELETE_HISTORY|<id|ALL>"));
            return;
        }
        String target = msg.arg(0).trim();
        try {
            Optional<PlayerRecord> meOpt = playerDao.findByUsername(from.getName());
            if (meOpt.isEmpty()) {
                from.send(ErrorMessages.error("NOT_LOGGED_IN", "Không tìm thấy tài khoản"));
                return;
            }
            int playerId = meOpt.get().id();

            if ("ALL".equalsIgnoreCase(target)) {
                historyDao.deleteAllByPlayer(playerId);
                from.send(HistoryMessages.historyDeleted("ALL"));
                sendHistoryList(from, playerId);
                return;
            }

            int historyId;
            try {
                historyId = Integer.parseInt(target);
            } catch (NumberFormatException e) {
                from.send(ErrorMessages.error("BAD_MESSAGE", "ID lịch sử không hợp lệ"));
                return;
            }

            boolean deleted = historyDao.deleteById(historyId, playerId);
            if (!deleted) {
                from.send(ErrorMessages.error("HISTORY_NOT_FOUND", "Không tìm thấy dòng lịch sử cần xóa"));
                return;
            }
            from.send(HistoryMessages.historyDeleted(String.valueOf(historyId)));
            sendHistoryList(from, playerId);
        } catch (SQLException e) {
            System.out.println("[DB] Lỗi DELETE_HISTORY: " + e.getMessage());
            from.send(ErrorMessages.error("DB_UNAVAILABLE", "Không thể xóa lịch sử đấu trong CSDL"));
        }
    }

    private void sendHistoryList(RemotePlayer from, int playerId) throws SQLException {
        List<HistoryEntry> entries = historyDao.listByPlayer(playerId);
        String encoded = entries.stream()
                .map(HistoryEntry::encode)
                .collect(Collectors.joining(";"));
        from.send(HistoryMessages.historyList(encoded));
    }
}
