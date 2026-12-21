package caro.client.model;

public record GameInfo(
        String roomId,
        String mySymbol,
        String opponentName,
        String firstSymbol,
        boolean vsBot,
        boolean spectator,
        String playerXName,
        String playerOName,
        String encodedMoves
) {
    public GameInfo(String roomId, String mySymbol, String opponentName, String firstSymbol, boolean vsBot) {
        this(roomId, mySymbol, opponentName, firstSymbol, vsBot, false, "", "", "");
    }

    public static GameInfo spectating(String roomId, String playerXName, String playerOName,
                                      String firstSymbol, String encodedMoves) {
        return new GameInfo(roomId, firstSymbol, "", firstSymbol, false, true,
                playerXName == null ? "" : playerXName,
                playerOName == null ? "" : playerOName,
                encodedMoves == null ? "" : encodedMoves);
    }
}
