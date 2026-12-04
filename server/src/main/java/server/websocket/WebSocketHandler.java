package server.websocket;

import io.javalin.websocket.*;
import com.google.gson.Gson;
import websocket.commands.UserGameCommand;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final Gson gson = new Gson();

    @Override
    public void handleConnect(WsConnectContext ctx) {
        ctx.enableAutomaticPings();
        System.out.println("WebSocket connected");
    }

    @Override
    public void handleMessage(WsMessageContext ctx) {
        try {
            UserGameCommand command = gson.fromJson(
                    ctx.message(), UserGameCommand.class);

            if (command == null || command.getCommandType() == null) {
                System.out.println("Invalid WebSocket command.");
                return;
            }

            switch (command.getCommandType()) {
                case CONNECT:
                    System.out.println("CONNECT command received");
                    break;
                case MAKE_MOVE:
                    System.out.println("MAKE_MOVE command received");
                    break;
                case LEAVE:
                    System.out.println("LEAVE command received");
                    break;
                case RESIGN:
                    System.out.println("RESIGN command received");
                    break;
            }

        } catch (RuntimeException e) {
            System.out.println("Invalid WebSocket message: " + e.getMessage());
        }
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        System.out.println("WebSocket disconnected");
    }
}
