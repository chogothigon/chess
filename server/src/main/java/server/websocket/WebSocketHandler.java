package server.websocket;

import chess.ChessPosition;
import io.javalin.websocket.*;
import com.google.gson.Gson;
import websocket.commands.UserGameCommand;
import dataaccess.AuthDAO;
import dataaccess.GameDAO;
import dataaccess.DataAccessException;
import websocket.messages.ServerMessage;
import model.GameData;
import chess.ChessGame;
import chess.InvalidMoveException;

public class WebSocketHandler implements WsConnectHandler, WsMessageHandler, WsCloseHandler {

    private final Gson gson = new Gson();
    private final AuthDAO authDAO;
    private final GameDAO gameDAO;
    private final ConnectionManager connections = new ConnectionManager();

    public WebSocketHandler(AuthDAO authDAO, GameDAO gameDAO) {
        this.authDAO = authDAO;
        this.gameDAO = gameDAO;
    }

    @Override
    public void handleConnect(WsConnectContext ctx) {
        ctx.enableAutomaticPings();
        System.out.println("WebSocket connected");
    }

    @Override
    public void handleMessage(WsMessageContext ctx) {
        try {
            UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);

            if (command == null || command.getCommandType() == null) {
                ctx.send(gson.toJson(ServerMessage.error("Error: Invalid command.")));
                return;
            }

            switch (command.getCommandType()) {
                case CONNECT:
                    connect(command, ctx);
                    break;
                case LEAVE:
                    leave(command, ctx);
                    break;
                case RESIGN:
                    resign(command, ctx);
                    break;
                case MAKE_MOVE:
                    makeMove(command, ctx);
                    break;
                default:
                    ctx.send(gson.toJson(ServerMessage.error("Error: Command not implemented yet.")));
                    break;
            }

        } catch (DataAccessException e) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Could not access database.")));
        } catch (RuntimeException e) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Invalid command.")));
        }
    }

    private String formatPosition(ChessPosition position) {
        char column = (char) ('a' + position.getColumn() - 1);
        return "" + column + position.getRow();
    }

    private void connect(UserGameCommand command, WsMessageContext ctx) throws DataAccessException {
        String authToken = command.getAuthToken();
        Integer gameID = command.getGameID();

        if (authToken == null || gameID == null || gameID <= 0) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Invalid connection request.")));
            return;
        }

        var auth = authDAO.getAuth(authToken);

        if (auth == null) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Invalid auth token.")));
            return;
        }

        var game = gameDAO.getGame(gameID);

        if (game == null) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Game not found.")));
            return;
        }

        ctx.send(gson.toJson(ServerMessage.loadGame(game.game())));
        connections.addConnection(ctx.session, gameID, auth.username());
        String notification;

        if (auth.username().equals(game.whiteUsername())) {
            notification = auth.username() + " joined the game as WHITE.";
        } else if (auth.username().equals(game.blackUsername())) {
            notification = auth.username() + " joined the game as BLACK.";
        } else {
            notification = auth.username() + " joined as an observer.";
        }

        connections.broadcast(gameID, ctx.session, ServerMessage.notification(notification));
    }

    private void leave(UserGameCommand command, WsMessageContext ctx) throws DataAccessException {
        String authToken = command.getAuthToken();
        Integer gameID = command.getGameID();

        if (authToken == null || gameID == null || gameID <= 0) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Invalid leave request.")));
            return;
        }

        var auth = authDAO.getAuth(authToken);

        if (auth == null || !connections.isConnected(ctx.session, gameID, auth.username())) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Not connected to this game.")));
            return;
        }

        var game = gameDAO.getGame(gameID);

        if (game == null) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Game not found.")));
            return;
        }

        String username = auth.username();
        String white = game.whiteUsername();
        String black = game.blackUsername();

        if (username.equals(white)) {
            white = null;
        } else if (username.equals(black)) {
            black = null;
        }

        // Only update the database if a player left.
        if (username.equals(game.whiteUsername()) || username.equals(game.blackUsername())) {
            var updatedGame = new GameData(game.gameID(), white, black, game.gameName(), game.game());
            gameDAO.updateGame(updatedGame);
        }

        connections.removeConnection(ctx.session);
        connections.broadcast(gameID, ctx.session, ServerMessage.notification(username + " left the game."));
    }

    private void resign(UserGameCommand command, WsMessageContext ctx) throws DataAccessException {
        String authToken = command.getAuthToken();
        Integer gameID = command.getGameID();

        if (authToken == null || gameID == null || gameID <= 0) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Invalid resign request.")));
            return;
        }

        var auth = authDAO.getAuth(authToken);

        if (auth == null || !connections.isConnected(ctx.session, gameID, auth.username())) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Not connected to this game.")));
            return;
        }

        var game = gameDAO.getGame(gameID);

        if (game == null || game.game() == null) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Game not found.")));
            return;
        }

        String username = auth.username();

        if (!username.equals(game.whiteUsername()) && !username.equals(game.blackUsername())) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Observers cannot resign.")));
            return;
        }

        if (game.game().isGameOver()) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Game is already over.")));
            return;
        }

        game.game().setGameOver(true);
        gameDAO.updateGame(game);
        connections.broadcast(gameID, null, ServerMessage.notification(username + " resigned from the game."));
    }

    private void makeMove(UserGameCommand command, WsMessageContext ctx) throws DataAccessException {
        String authToken = command.getAuthToken();
        Integer gameID = command.getGameID();
        var move = command.getMove();

        if (authToken == null || gameID == null || gameID <= 0 || move == null || move.getStartPosition() == null || move.getEndPosition() == null) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Invalid move request.")));
            return;
        }

        var auth = authDAO.getAuth(authToken);

        if (auth == null || !connections.isConnected(ctx.session, gameID, auth.username())) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Not connected to this game.")));
            return;
        }

        var game = gameDAO.getGame(gameID);

        if (game == null || game.game() == null) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Game not found.")));
            return;
        }

        ChessGame chessGame = game.game();

        if (chessGame.isGameOver()) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Game is over.")));
            return;
        }

        ChessGame.TeamColor turn = chessGame.getTeamTurn();
        String currentPlayer = turn == ChessGame.TeamColor.WHITE ? game.whiteUsername() : game.blackUsername();

        if (!auth.username().equals(currentPlayer)) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Not your turn.")));
            return;
        }

        try {
            chessGame.makeMove(move);
        } catch (InvalidMoveException e) {
            ctx.send(gson.toJson(ServerMessage.error("Error: Illegal move.")));
            return;
        }

        ChessGame.TeamColor nextTurn = chessGame.getTeamTurn();
        String nextPlayer = nextTurn == ChessGame.TeamColor.WHITE ? game.whiteUsername() : game.blackUsername();
        String gameStatus = null;

        if (chessGame.isInCheckmate(nextTurn)) {
            chessGame.setGameOver(true);
            gameStatus = nextPlayer + " is in checkmate.";
        } else if (chessGame.isInStalemate(nextTurn)) {
            chessGame.setGameOver(true);
            gameStatus = "Game ended in stalemate.";
        } else if (chessGame.isInCheck(nextTurn)) {
            gameStatus = nextPlayer + " is in check.";
        }

        gameDAO.updateGame(game);
        connections.broadcast(gameID, null, ServerMessage.loadGame(chessGame));
        String notification = auth.username()
                + " moved " + formatPosition(move.getStartPosition())
                + " to " + formatPosition(move.getEndPosition()) + ".";
        connections.broadcast(gameID, ctx.session, ServerMessage.notification(notification));

        if (gameStatus != null) {
            connections.broadcast(gameID, null, ServerMessage.notification(gameStatus));
        }
    }

    @Override
    public void handleClose(WsCloseContext ctx) {
        connections.removeConnection(ctx.session);
        System.out.println("WebSocket disconnected");
    }
}
