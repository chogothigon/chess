package ui;

import client.ServerFacade;
import model.GameData;
import java.util.Scanner;
import chess.ChessGame;
import client.websocket.ServerMessageObserver;
import websocket.messages.ServerMessage;
import chess.ChessMove;
import chess.ChessPosition;
import chess.ChessPiece;

public class ChessClient implements ServerMessageObserver {
    private final Scanner scanner = new Scanner(System.in);
    private final ServerFacade facade = new ServerFacade(8080);
    private final Object consoleLock = new Object();
    private boolean waitingForCommand = false;
    private boolean running = true;
    private String authToken;
    private GameData[] listedGames = new GameData[0];
    private final BoardRenderer renderer = new BoardRenderer();
    private volatile ChessGame currentGame;
    private volatile boolean blackPerspective;
    private boolean inGame = false;
    private int currentGameID = -1;

    public void run() {
        System.out.println("♕ Welcome to Chess. Sign in to start. ♕");
        printPreloginMenu();

        while (running) {
            synchronized (consoleLock) {
                waitingForCommand = true;
                System.out.print("Enter command: ");
            }

            if (!scanner.hasNextLine()) {
                break;
            }

            String input = scanner.nextLine().trim();

            synchronized (consoleLock) {
                waitingForCommand = false;
            }

            if (input.isEmpty()) {
                System.out.println("Invalid command.");
                continue;
            }

            String[] parts = input.split("\\s+");
            String command = parts[0].toLowerCase();

            if (inGame) {
                handleGameplay(command, parts);
                continue;
            }

            if (authToken != null) {
                handlePostlogin(command, parts);
                continue;
            }

            switch (command) {
                case "l", "login":
                    login(parts);
                    break;
                case "r", "register":
                    register(parts);
                    break;
                case "q", "quit":
                    if (validNoArgs(parts)) {
                        running = false;
                    }
                    break;
                case "h", "help":
                    if (validNoArgs(parts)) {
                        printPreloginMenu();
                    }
                    break;
                default:
                    System.out.println("Invalid command.");
                    break;
            }
        }

        System.out.println("Goodbye!");
    }

    private void printPreloginMenu() {
        System.out.println();
        System.out.println("Options:");
        System.out.println("Login as an existing user: \"l\", \"login\" <USERNAME> <PASSWORD>");
        System.out.println("Register a new user: \"r\", \"register\" <USERNAME> <PASSWORD> <EMAIL>");
        System.out.println("Exit the program: \"q\", \"quit\"");
        System.out.println("Show options: \"h\", \"help\"");
    }

    private void printPostloginMenu() {
        System.out.println();
        System.out.println("Options:");
        System.out.println("List current games: \"ls\", \"list\"");
        System.out.println("Create a new game: \"c\", \"create\" <GAME_NAME>");
        System.out.println("Join a game: \"j\", \"join\" <GAME NUMBER> <COLOR>");
        System.out.println("Watch a game: \"w\", \"watch\" <GAME NUMBER>");
        System.out.println("Logout: \"l\", \"logout\"");
        System.out.println("Show options: \"h\", \"help\"");
        System.out.println("Exit the program: \"q\", \"quit\"");
    }

    private void handlePostlogin(String command, String[] parts) {
        switch (command) {
            case "ls", "list":
                if (validNoArgs(parts)) {
                    listGames();
                }
                break;
            case "c", "create":
                createGame(parts);
                break;
            case "j", "join":
                joinGame(parts);
                break;
            case "w", "watch":
                watchGame(parts);
                break;
            case "l", "logout":
                if (validNoArgs(parts)) {
                    logout(parts);
                }
                break;
            case "h", "help":
                if (validNoArgs(parts)) {
                    printPostloginMenu();
                }
                break;
            case "q", "quit":
                if (validNoArgs(parts)) {
                    running = false;
                }
                break;
            default:
                System.out.println("Invalid command.");
                break;
        }
    }

    private void login(String[] parts) {
        if (parts.length != 3) {
            System.out.println("Usage: login <USERNAME> <PASSWORD>");
            return;
        }

        String username = parts[1];
        String password = parts[2];

        try {
            var result = facade.login(username, password);
            authToken = result.authToken();

            System.out.println("Successfully logged in as " + result.username());
            printPostloginMenu();

        } catch (RuntimeException e) {
            System.out.println("Login failed: " + e.getMessage());
        }
    }

    private void register(String[] parts) {
        if (parts.length != 4) {
            System.out.println("Usage: register <USERNAME> <PASSWORD> <EMAIL>");
            return;
        }

        String username = parts[1];
        String password = parts[2];
        String email = parts[3];

        try {
            var result = facade.register(username, password, email);
            authToken = result.authToken();

            System.out.println("Successfully registered as " + result.username());
            printPostloginMenu();

        } catch (RuntimeException e) {
            System.out.println("Registration failed: " + e.getMessage());
        }
    }

    private void createGame(String[] parts) {
        if (parts.length != 2) {
            System.out.println("Usage: create <GAME_NAME> (no spaces)");
            return;
        }

        String gameName = parts[1];

        try {
            facade.createGame(authToken, gameName);
            System.out.println("Successfully created game: " + gameName);
        } catch (RuntimeException e) {
            System.out.println("Could not create game: " + e.getMessage());
        }
    }

    private void listGames() {
        try {
            listedGames = facade.listGames(authToken);

            if (listedGames.length == 0) {
                System.out.println("There are no games available.");
                return;
            }

            System.out.println("Current Games:");

            for (int i = 0; i < listedGames.length; i++) {
                GameData game = listedGames[i];

                String white = game.whiteUsername();
                String black = game.blackUsername();

                if (white == null) {
                    white = "Available";
                }

                if (black == null) {
                    black = "Available";
                }

                System.out.println((i + 1) + ". " + game.gameName() + " | White: " + white + " | Black: " + black);
            }

        } catch (RuntimeException e) {
            listedGames = new GameData[0];
            System.out.println("Could not list games: " + e.getMessage());
        }
    }

    private void joinGame(String[] parts) {
        if (parts.length != 3) {
            System.out.println("Usage: join <GAME NUMBER> <COLOR>");
            return;
        }

        int gameNumber;

        try {
            gameNumber = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            System.out.println("Game number must be a number.");
            return;
        }

        if (gameNumber < 1 || gameNumber > listedGames.length) {
            System.out.println("Invalid game number. Use list to see available games.");
            return;
        }

        String color = parts[2].toUpperCase();

        if (!color.equals("WHITE") && !color.equals("BLACK")) {
            System.out.println("Color must be WHITE or BLACK.");
            return;
        }

        int gameID = listedGames[gameNumber - 1].gameID();

        try {
            facade.joinGame(authToken, gameID, color);
            System.out.println("Joined " + listedGames[gameNumber - 1].gameName() + " as " + color);
            startGameplay(gameID, color.equals("BLACK"));
        } catch (RuntimeException e) {
            System.out.println("Could not join game: " + e.getMessage());
        }
    }

    private void startGameplay(int gameID, boolean black) {
        currentGameID = gameID;
        blackPerspective = black;
        currentGame = null;
        inGame = true;

        try {
            facade.connectGame(authToken, gameID, this);
            System.out.println("Connected to game.");
            printGameplayMenu();
        } catch (RuntimeException e) {
            inGame = false;
            currentGameID = -1;
            currentGame = null;
            System.out.println("Could not connect to game: " + e.getMessage());
        }
    }

    private void watchGame(String[] parts) {
        if (parts.length != 2) {
            System.out.println("Usage: watch <GAME NUMBER>");
            return;
        }

        int gameNumber;

        try {
            gameNumber = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            System.out.println("Game number must be a number.");
            return;
        }

        if (gameNumber < 1 || gameNumber > listedGames.length) {
            System.out.println("Invalid game number. Use list to see available games.");
            return;
        }

        var game = listedGames[gameNumber - 1];

        System.out.println("Watching game: " + game.gameName());
        startGameplay(game.gameID(), false);
    }

    private void logout(String[] parts) {
        if (!validNoArgs(parts)) {
            return;
        }

        try {
            facade.logout(authToken);
            authToken = null;
            listedGames = new GameData[0];

            System.out.println("Successfully logged out.");
            printPreloginMenu();

        } catch (RuntimeException e) {
            System.out.println("Logout failed: " + e.getMessage());
        }
    }

    private void makeMove(String[] parts) {
        if (parts.length != 3 && parts.length != 4) {
            System.out.println("Usage: move <FROM> <TO> [PROMOTION]");
            return;
        }

        try {
            ChessPosition start = parsePosition(parts[1]);
            ChessPosition end = parsePosition(parts[2]);

            ChessPiece.PieceType promotion = null;

            if (parts.length == 4) {
                promotion = ChessPiece.PieceType.valueOf(parts[3].toUpperCase());

                if (promotion != ChessPiece.PieceType.QUEEN && promotion != ChessPiece.PieceType.ROOK && promotion != ChessPiece.PieceType.BISHOP && promotion != ChessPiece.PieceType.KNIGHT) {
                    System.out.println("Invalid promotion piece.");
                    return;
                }
            }

            ChessMove move = new ChessMove(start, end, promotion);
            facade.makeMove(authToken, currentGameID, move);

        } catch (IllegalArgumentException e) {
            System.out.println("Invalid position or promotion piece.");
        } catch (RuntimeException e) {
            System.out.println("Could not make move: " + e.getMessage());
        }
    }

    private void resignGame() {
        System.out.print("Are you sure you want to resign? (yes/no): ");
        String answer = scanner.nextLine().trim();

        if (!answer.equalsIgnoreCase("yes")) {
            System.out.println("Resignation cancelled.");
            return;
        }

        try {
            facade.resignGame(authToken, currentGameID);
        } catch (RuntimeException e) {
            System.out.println("Could not resign: " + e.getMessage());
        }
    }

    private void highlightMoves(String[] parts) {
        if (parts.length != 2) {
            System.out.println("Usage: highlight <POSITION>");
            return;
        }

        if (currentGame == null) {
            System.out.println("Waiting for game board.");
            return;
        }

        try {
            ChessPosition position = parsePosition(parts[1]);

            if (currentGame.getBoard().getPiece(position) == null) {
                System.out.println("No piece at that position.");
                return;
            }

            renderer.drawHighlightedBoard(currentGame, blackPerspective, position);

        } catch (IllegalArgumentException e) {
            System.out.println("Invalid position. Use a square like e2.");
        }
    }

    private ChessPosition parsePosition(String input) {
        input = input.toLowerCase();

        if (input.length() != 2) {
            throw new IllegalArgumentException("Invalid position.");
        }

        char column = input.charAt(0);
        char row = input.charAt(1);

        if (column < 'a' || column > 'h' || row < '1' || row > '8') {
            throw new IllegalArgumentException("Invalid position.");
        }

        int col = column - 'a' + 1;
        int rowNumber = row - '0';

        return new ChessPosition(rowNumber, col);
    }

    private boolean validNoArgs(String[] parts) {
        if (parts.length != 1) {
            System.out.println("This command does not take any arguments.");
            return false;
        }

        return true;
    }

    private void printGameplayMenu() {
        System.out.println();
        System.out.println("Gameplay Options:");
        System.out.println("Make move: \"m\", \"move\" <FROM> <TO> [PROMOTION]");
        System.out.println("Highlight legal moves: \"hl\", \"highlight\" <POSITION>");
        System.out.println("Resign from game: \"r\", \"resign\"");
        System.out.println("Redraw board: \"rd\", \"redraw\"");
        System.out.println("Leave game: \"l\", \"leave\"");
        System.out.println("Show options: \"h\", \"help\"");
    }

    private void handleGameplay(String command, String[] parts) {
        switch (command) {
            case "m", "move":
                makeMove(parts);
                break;

            case "hl", "highlight":
                highlightMoves(parts);
                break;

            case "r", "resign":
                if (validNoArgs(parts)) {
                    resignGame();
                }
                break;

            case "h", "help":
                if (validNoArgs(parts)) {
                    printGameplayMenu();
                }
                break;

            case "rd", "redraw":
                if (validNoArgs(parts)) {
                    if (currentGame != null) {
                        renderer.drawGameBoard(currentGame, blackPerspective);
                    } else {
                        System.out.println("Waiting for game board.");
                    }
                }
                break;

            case "l", "leave":
                if (validNoArgs(parts)) {
                    try {
                        facade.leaveGame(authToken, currentGameID);
                        facade.closeGameConnection();

                        inGame = false;
                        currentGameID = -1;
                        currentGame = null;

                        System.out.println("Left the game.");
                        printPostloginMenu();

                    } catch (RuntimeException e) {
                        System.out.println("Could not leave game: " + e.getMessage());
                    }
                }
                break;

            default:
                System.out.println("Invalid gameplay command.");
                break;
        }
    }

    @Override
    public void notify(ServerMessage message) {
        if (message == null || message.getServerMessageType() == null) {
            return;
        }

        synchronized (consoleLock) {
            if (waitingForCommand) {
                System.out.print("\r" + EscapeSequences.ERASE_LINE);
            }

            switch (message.getServerMessageType()) {
                case LOAD_GAME:
                    currentGame = message.getGame();
                    if (currentGame != null) {
                        renderer.drawGameBoard(currentGame, blackPerspective);
                    }
                    break;

                case NOTIFICATION:
                    System.out.println("[Game] " + message.getMessage());
                    break;

                case ERROR:
                    System.out.println(message.getErrorMessage());
                    break;
            }

            if (waitingForCommand) {
                System.out.print("Enter command: ");
            }
        }
    }

}
