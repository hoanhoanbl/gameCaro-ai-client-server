package caro.client.model;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.ArrayList;
import java.util.List;

/**
 * Model quản lý danh sách phòng phía Client (FE-07).
 */
public class LobbyModel {
    private final ObservableList<RoomInfo> rooms = FXCollections.observableArrayList();
    private final ObservableList<FriendInfo> friends = FXCollections.observableArrayList();
    private final ObservableList<FriendInfo> pendingRequests = FXCollections.observableArrayList();
    private final ObservableList<HistoryItem> history = FXCollections.observableArrayList();

    public ObservableList<RoomInfo> getRooms() {
        return rooms;
    }

    public ObservableList<FriendInfo> getFriends() {
        return friends;
    }

    public ObservableList<FriendInfo> getPendingRequests() {
        return pendingRequests;
    }

    public ObservableList<HistoryItem> getHistory() {
        return history;
    }

    /**
     * Cập nhật danh sách từ chuỗi mã hóa ROOM_LIST: id:chủ_phòng:trạng_thái;…
     */
    public void updateFromEncoded(String encoded) {
        rooms.clear();
        if (encoded == null || encoded.isBlank()) return;
        String[] items = encoded.split(";");
        for (String item : items) {
            if (item.isBlank()) continue;
            String[] parts = item.split(":");
            if (parts.length >= 3) {
                rooms.add(new RoomInfo(parts[0], parts[1], parts[2]));
            }
        }
    }

    /**
     * Phân tích dữ liệu từ gói {@code FRIEND_LIST|friendsEncoded|requestsEncoded}.
     */
    public void updateFriendsFromEncoded(String friendsEncoded, String requestsEncoded) {
        List<FriendInfo> parsedFriends = new ArrayList<>();
        if (friendsEncoded != null && !friendsEncoded.isBlank()) {
            for (String item : friendsEncoded.split(";")) {
                if (item.isBlank()) continue;
                String[] parts = item.split(":", -1);
                if (parts.length >= 3) {
                    parsedFriends.add(new FriendInfo(parts[0], parts[1], "ONLINE".equalsIgnoreCase(parts[2])));
                }
            }
        }
        friends.setAll(parsedFriends);

        List<FriendInfo> parsedRequests = new ArrayList<>();
        if (requestsEncoded != null && !requestsEncoded.isBlank()) {
            for (String item : requestsEncoded.split(";")) {
                if (item.isBlank()) continue;
                String[] parts = item.split(":", -1);
                if (parts.length >= 1) {
                    String email = parts.length >= 2 ? parts[1] : "";
                    parsedRequests.add(new FriendInfo(parts[0], email, true));
                }
            }
        }
        pendingRequests.setAll(parsedRequests);
    }

    /**
     * Phân tích dữ liệu từ gói {@code HISTORY_LIST|id,opp,symbol,result,reason,vsBot,level,moves,time;...}.
     */
    public void updateHistoryFromEncoded(String encoded) {
        List<HistoryItem> parsed = new ArrayList<>();
        if (encoded != null && !encoded.isBlank()) {
            for (String item : encoded.split(";")) {
                if (item.isBlank()) continue;
                String[] parts = item.split(",", -1);
                if (parts.length >= 9) {
                    try {
                        parsed.add(new HistoryItem(
                                Integer.parseInt(parts[0].trim()),
                                parts[1],
                                parts[2],
                                parts[3],
                                parts[4],
                                Boolean.parseBoolean(parts[5]),
                                Integer.parseInt(parts[6].trim()),
                                Integer.parseInt(parts[7].trim()),
                                parts[8]
                        ));
                    } catch (NumberFormatException ignored) { }
                }
            }
        }
        history.setAll(parsed);
    }
}
