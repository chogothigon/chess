package client.websocket;

import com.google.gson.Gson;
import jakarta.websocket.*;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;
import java.io.IOException;
import java.net.URI;

public class WebSocketCommunicator extends Endpoint {

    private Session session;
    private final ServerMessageObserver observer;
    private final Gson gson = new Gson();

    public WebSocketCommunicator(String serverUrl, ServerMessageObserver observer) {this.observer = observer;
        try {
            String wsUrl = serverUrl.replaceFirst("^http", "ws") + "/ws";
            URI uri = URI.create(wsUrl);

            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            container.connectToServer(this, uri);
        } catch (DeploymentException | IOException e) {
            throw new RuntimeException("Could not connect to WebSocket server.", e);
        }
    }

    @Override
    public void onOpen(Session session, EndpointConfig config) {
        this.session = session;
        session.addMessageHandler(String.class, text -> {ServerMessage message = gson.fromJson(text, ServerMessage.class);observer.notify(message);});
    }


    public void sendCommand(UserGameCommand command) {
        try {
            session.getBasicRemote().sendText(gson.toJson(command));
        } catch (IOException e) {
            throw new RuntimeException("Could not send WebSocket command.", e);
        }
    }

    public void close() {
        try {
            if (session != null && session.isOpen()) {
                session.close();
            }
        } catch (IOException e) {
            throw new RuntimeException("Could not close WebSocket connection.", e);
        }
    }
}
