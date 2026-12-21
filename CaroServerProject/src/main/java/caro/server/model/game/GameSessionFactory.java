package caro.server.model.game;

import caro.server.model.dao.MatchRecorder;
import caro.server.model.player.Player;

public final class GameSessionFactory {
    private GameSessionFactory() { }

    /** Tạo ván có đồng hồ thật, {@link GameSession#TURN_SECONDS} giây mỗi lượt. */
    public static GameSession create(String roomId, Player x, Player o, GameEndListener listener, MatchRecorder recorder) {
        return new GameSession(roomId, x, o, listener, recorder, TurnClock.system(), GameSession.TURN_SECONDS);
    }
}
