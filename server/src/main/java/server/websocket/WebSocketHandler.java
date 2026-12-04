package server.websocket;

import io.javalin.websocket.*;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    @Override
    public void handleConnect(WsConnectContext ctx) {
        ctx.enableAutomaticPings();
        System.out.println("WebSocket connected");
    }

    @Override
    public void handleMessage(WsMessageContext ctx) {
        System.out.println("WebSocket message received");
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        System.out.println("WebSocket disconnected");
    }
}
