package caro.client.model;

import caro.client.net.NetworkClient;
import caro.common.protocol.Message;

import java.util.Collections;
import java.util.List;

public class ClientSession {
    private static final ClientSession INSTANCE = new ClientSession();
    public static ClientSession get() { return INSTANCE; }

    private User user;
    private String playerName;
    private boolean guest;
    private String currentRoomId;
    private GameInfo currentGame;
    private List<FriendInfo> friends = Collections.emptyList();

    private ClientSession() { }

    public String getCurrentRoomId() { return currentRoomId; }
    public void setCurrentRoomId(String currentRoomId) { this.currentRoomId = currentRoomId; }

    public User getUser() { return user; }
    public void setUser(User user) {
        this.user = user;
        if (user != null) {
            this.playerName = user.getName();
        }
    }

    public String playerName() { return playerName; }
    public void setPlayerName(String playerName) { this.playerName = playerName; }

    public boolean isGuest() { return guest; }
    public void setGuest(boolean guest) { this.guest = guest; }

    public GameInfo currentGame() { return currentGame; }
    public void setCurrentGame(GameInfo currentGame) { this.currentGame = currentGame; }

    public List<FriendInfo> getFriends() { return friends; }
    public void setFriends(List<FriendInfo> friends) {
        this.friends = friends != null ? List.copyOf(friends) : Collections.emptyList();
    }

    public void send(Message msg) {
        NetworkClient.get().send(msg);
    }
}
