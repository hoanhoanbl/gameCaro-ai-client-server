package caro.server.messages;

import caro.common.protocol.Message;

public final class AuthMessages {
    private AuthMessages() { }
    public static Message registered(String username) { return new Message("REGISTERED", username); }
    public static Message welcome(String username) { return new Message("WELCOME", username); }
    public static Message welcome(String username, String email) {
        return email != null && !email.isBlank()
                ? new Message("WELCOME", username, email)
                : new Message("WELCOME", username);
    }

    /** {@code WELCOME|username|email|wins|losses|draws} (FE-21). */
    public static Message welcome(String username, String email, int wins, int losses, int draws) {
        return new Message("WELCOME",
                username,
                email != null ? email.trim() : "",
                String.valueOf(wins),
                String.valueOf(losses),
                String.valueOf(draws));
    }

    public static Message loggedOut() { return new Message("LOGGED_OUT"); }
}
