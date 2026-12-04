package websocket.messages;

import java.util.Objects;
import chess.ChessGame;

/**
 * Represents a Message the server can send through a WebSocket
 * <p>
 * Note: You can add to this class, but you should not alter the existing
 * methods.
 */
public class ServerMessage {
    ServerMessageType serverMessageType;

    public enum ServerMessageType {
        LOAD_GAME,
        ERROR,
        NOTIFICATION
    }

    private ChessGame game;
    private String errorMessage;
    private String message;

    public ServerMessage(ServerMessageType type) {
        this.serverMessageType = type;
    }

    public ServerMessageType getServerMessageType() {
        return this.serverMessageType;
    }

    public static ServerMessage loadGame(ChessGame game) {
        ServerMessage result = new ServerMessage(ServerMessageType.LOAD_GAME);
        result.game = game;
        return result;
    }

    public static ServerMessage error(String errorMessage) {
        ServerMessage result = new ServerMessage(ServerMessageType.ERROR);
        result.errorMessage = errorMessage;
        return result;
    }

    public static ServerMessage notification(String message) {
        ServerMessage result = new ServerMessage(ServerMessageType.NOTIFICATION);
        result.message = message;
        return result;
    }

    public ChessGame getGame() {
        return game;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getMessage() {
        return message;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ServerMessage that)) {
            return false;
        }
        return getServerMessageType() == that.getServerMessageType();
    }

    @Override
    public int hashCode() {
        return Objects.hash(getServerMessageType());
    }
}
