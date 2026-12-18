package caro.server.messages;

import caro.common.protocol.Message;

/**
 * Tạo các thông điệp kết bạn và mời bạn vào phòng (Server -> Client).
 */
public final class FriendMessages {
    private FriendMessages() { }

    /** {@code FRIEND_LIST|friendsEncoded|requestsEncoded}. */
    public static Message friendList(String friendsEncoded, String requestsEncoded) {
        return new Message("FRIEND_LIST",
                friendsEncoded != null ? friendsEncoded : "",
                requestsEncoded != null ? requestsEncoded : "");
    }

    /** {@code FRIEND_REQUEST|fromUsername|fromEmail}. */
    public static Message friendRequest(String fromUsername, String fromEmail) {
        return new Message("FRIEND_REQUEST",
                fromUsername,
                fromEmail != null ? fromEmail : "");
    }

    /** {@code FRIEND_ADDED|username}. */
    public static Message friendAdded(String username) {
        return new Message("FRIEND_ADDED", username);
    }

    /** {@code ROOM_INVITE|roomId|fromUsername}. */
    public static Message roomInvite(String roomId, String fromUsername) {
        return new Message("ROOM_INVITE", roomId, fromUsername);
    }
}
