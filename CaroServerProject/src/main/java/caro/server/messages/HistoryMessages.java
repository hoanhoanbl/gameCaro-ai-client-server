package caro.server.messages;

import caro.common.protocol.Message;

/**
 * Thông điệp lịch sử đấu (Server -> Client).
 */
public final class HistoryMessages {
    private HistoryMessages() { }

    /** {@code HISTORY_LIST|id,opponent,symbol,result,reason,vsBot,botLevel,moves,time;...} */
    public static Message historyList(String encoded) {
        return new Message("HISTORY_LIST", encoded != null ? encoded : "");
    }

    /** {@code HISTORY_DELETED|idOrAll} */
    public static Message historyDeleted(String target) {
        return new Message("HISTORY_DELETED", target != null ? target : "");
    }

    /** {@code STATS_UPDATED|wins|losses|draws} */
    public static Message statsUpdated(int wins, int losses, int draws) {
        return new Message("STATS_UPDATED",
                String.valueOf(wins), String.valueOf(losses), String.valueOf(draws));
    }
}
