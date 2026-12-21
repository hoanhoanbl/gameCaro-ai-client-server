package caro.client.view;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import caro.client.model.GameModel;
import caro.common.model.Board;
import caro.common.model.Symbol;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * Vẽ bàn cờ 15x15 phong cách "Vở Ô Ly" theo {@link GameModel} (R2: không gửi mạng, không chứa luật cờ).
 * Tự vẽ lại khi bàn, nước cuối, hover hoặc kết quả ván thay đổi.
 */
public class BoardCanvas extends Canvas {
    public static final double CELL = 46;
    private static final double PAD = 2;

    private static final Color BG = Color.web("#FFFEFA");
    private static final Color GRID = Color.web("#9AA6C6");
    private static final Color OUTER_BORDER = Color.web("#1E2A47");
    private static final Color LAST_MOVE = Color.web("#FFF1B8");
    private static final Color X_COLOR = Color.web("#C8283C");
    private static final Color O_COLOR = Color.web("#1E4FD8");
    private static final Color WIN_LINE = Color.web("#C8283C", 0.92);

    private GameModel model;
    private BiConsumer<Integer, Integer> onCellClicked;
    private int hoverRow = -1;
    private int hoverCol = -1;

    public BoardCanvas() {
        super(Board.SIZE * CELL + 2 * PAD, Board.SIZE * CELL + 2 * PAD);
        setOnMouseClicked(e -> {
            if (onCellClicked == null) return;
            int col = (int) Math.floor((e.getX() - PAD) / CELL);
            int row = (int) Math.floor((e.getY() - PAD) / CELL);
            if (Board.isInside(row, col)) onCellClicked.accept(row, col);
        });
        setOnMouseMoved(e -> {
            int col = (int) Math.floor((e.getX() - PAD) / CELL);
            int row = (int) Math.floor((e.getY() - PAD) / CELL);
            if (!Board.isInside(row, col)) {
                row = -1;
                col = -1;
            }
            if (row != hoverRow || col != hoverCol) {
                hoverRow = row;
                hoverCol = col;
                draw();
            }
        });
        setOnMouseExited(e -> {
            if (hoverRow != -1 || hoverCol != -1) {
                hoverRow = -1;
                hoverCol = -1;
                draw();
            }
        });
        draw();
    }

    public void setModel(GameModel model) {
        this.model = model;
        model.boardVersionProperty().addListener((obs, o, n) -> draw());
        model.lastMove.addListener((obs, o, n) -> draw());
        model.outcome.addListener((obs, o, n) -> draw());
        model.replayStepProperty().addListener((obs, o, n) -> draw());
        draw();
    }

    /** Nhận (row, col) của ô vừa click. */
    public void setOnCellClicked(BiConsumer<Integer, Integer> handler) { this.onCellClicked = handler; }

    private void draw() {
        GraphicsContext g = getGraphicsContext2D();
        g.setFill(BG);
        g.fillRect(0, 0, getWidth(), getHeight());

        double boardPx = Board.SIZE * CELL;

        if (model != null && model.lastMove.get() != null) {
            GameModel.Cell last = model.lastMove.get();
            g.setFill(LAST_MOVE);
            g.fillRect(PAD + last.col() * CELL, PAD + last.row() * CELL, CELL, CELL);
        }

        List<GameModel.Cell> winLine = model == null || model.outcome.get() == null || !model.isViewingFinalStep()
                ? List.of() : model.outcome.get().winLine();
        if (!winLine.isEmpty()) {
            g.setFill(LAST_MOVE);
            for (GameModel.Cell c : winLine) {
                g.fillRect(PAD + c.col() * CELL, PAD + c.row() * CELL, CELL, CELL);
            }
        }

        // Đường kẻ lưới bàn cờ #9AA6C6 dày 1.5px
        g.setStroke(GRID);
        g.setLineWidth(1.5);
        for (int i = 1; i < Board.SIZE; i++) {
            double p = PAD + i * CELL;
            g.strokeLine(PAD, p, PAD + boardPx, p);
            g.strokeLine(p, PAD, p, PAD + boardPx);
        }

        // Viền ngoài 2px mực #1E2A47
        g.setStroke(OUTER_BORDER);
        g.setLineWidth(2.0);
        g.strokeRect(PAD, PAD, boardPx, boardPx);

        if (model == null) return;

        // Hover preview quân mờ trên ô trống khi đến lượt
        if (model.isMyTurn() && Board.isInside(hoverRow, hoverCol) && model.board.isEmpty(hoverRow, hoverCol)) {
            g.save();
            g.setGlobalAlpha(0.28);
            drawSymbol(g, model.mySymbol.get(), hoverRow, hoverCol);
            g.restore();
        }

        // Vẽ các quân đã đặt với nét bút 4.5px đầu tròn
        for (int r = 0; r < Board.SIZE; r++) {
            for (int c = 0; c < Board.SIZE; c++) {
                Symbol s = model.board.get(r, c);
                if (s != Symbol.EMPTY) {
                    drawSymbol(g, s, r, c);
                }
            }
        }

        if (winLine.size() >= 2) {
            GameModel.Cell a = winLine.get(0), b = winLine.get(winLine.size() - 1);
            g.setStroke(WIN_LINE);
            g.setLineWidth(5.0);
            g.setLineCap(StrokeLineCap.ROUND);
            g.strokeLine(centerOf(a.col()), centerOf(a.row()), centerOf(b.col()), centerOf(b.row()));
        }
    }

    private void drawSymbol(GraphicsContext g, Symbol s, int row, int col) {
        double m = CELL * 0.24;
        double x = PAD + col * CELL;
        double y = PAD + row * CELL;
        g.setLineWidth(4.5);
        g.setLineCap(StrokeLineCap.ROUND);
        if (s == Symbol.X) {
            g.setStroke(X_COLOR);
            g.strokeLine(x + m, y + m, x + CELL - m, y + CELL - m);
            g.strokeLine(x + CELL - m, y + m, x + m, y + CELL - m);
        } else if (s == Symbol.O) {
            g.setStroke(O_COLOR);
            g.strokeOval(x + m, y + m, CELL - 2 * m, CELL - 2 * m);
        }
    }

    private static double centerOf(int index) { return PAD + index * CELL + CELL / 2; }
}
