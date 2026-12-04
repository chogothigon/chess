package server.websocket;

import com.google.gson.Gson;
import org.eclipse.jetty.websocket.api.Session;
import websocket.messages.ServerMessage;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ConnectionManager {

    private final Map<Session, Connection> connections = new ConcurrentHashMap<>();
    private final Gson gson = new Gson();

    public void addConnection(Session session, int gameID, String username) {
        connections.put(session, new Connection(gameID, username));
    }

    public void removeConnection(Session session) {
        connections.remove(session);
    }

    public void broadcast(int gameID, Session excludedSession, ServerMessage message) {
        String json = gson.toJson(message);

        for (var entry : connections.entrySet()) {
            Session session = entry.getKey();
            Connection connection = entry.getValue();

            if (connection.gameID() != gameID || session.equals(excludedSession)) {
                continue;
            }

            if (!session.isOpen()) {
                connections.remove(session);
                continue;
            }

            try {
                synchronized (session) {
                    session.getRemote().sendString(json);
                }
            } catch (IOException e) {
                connections.remove(session);
            }
        }
    }

    public boolean isConnected(Session session, int gameID, String username) {
        Connection connection = connections.get(session);
        return connection != null && connection.gameID() == gameID && connection.username().equals(username);
    }

    private record Connection(int gameID, String username) {
    }
}
