package caro.client.view;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;

/**
 * Nền giấy vở ô ly 28px (#F4EFE1 kèm đường kẻ rgba(37,70,150,0.13) dày 1px),
 * tự vẽ lại khi cửa sổ thay đổi kích thước.
 */
public class NotebookGridPane extends Pane {
    private static final double GRID_STEP = 28.0;
    private static final Color PAPER_BG = Color.web("#F4EFE1");
    private static final Color GRID_LINE = Color.rgb(37, 70, 150, 0.13);

    private final Canvas canvas = new Canvas();

    public NotebookGridPane() {
        setMouseTransparent(true);
        getChildren().add(canvas);
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (Math.abs(canvas.getWidth() - w) > 0.5 || Math.abs(canvas.getHeight() - h) > 0.5) {
            canvas.setWidth(w);
            canvas.setHeight(h);
            drawGrid(w, h);
        }
    }

    private void drawGrid(double w, double h) {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.setFill(PAPER_BG);
        g.fillRect(0, 0, w, h);

        g.setStroke(GRID_LINE);
        g.setLineWidth(1.0);
        for (double x = GRID_STEP; x < w; x += GRID_STEP) {
            double px = Math.floor(x) + 0.5;
            g.strokeLine(px, 0, px, h);
        }
        for (double y = GRID_STEP; y < h; y += GRID_STEP) {
            double py = Math.floor(y) + 0.5;
            g.strokeLine(0, py, w, py);
        }
    }
}
