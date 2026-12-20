package caro.client.view;

import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.StrokeLineCap;

/**
 * Vẽ ký hiệu quân X đỏ (#C8283C) và quân O xanh (#1E4FD8) bằng nét bút tròn (Line/Circle).
 */
public final class SymbolIcon {
    public static final Color COLOR_X = Color.web("#C8283C");
    public static final Color COLOR_O = Color.web("#1E4FD8");

    private SymbolIcon() { }

    public static Node createX(double size, double strokeWidth) {
        Pane p = new Pane();
        p.setMinSize(size, size);
        p.setPrefSize(size, size);
        p.setMaxSize(size, size);
        double m = size * 0.2;
        Line l1 = new Line(m, m, size - m, size - m);
        Line l2 = new Line(size - m, m, m, size - m);
        for (Line l : new Line[]{l1, l2}) {
            l.setStroke(COLOR_X);
            l.setStrokeWidth(strokeWidth);
            l.setStrokeLineCap(StrokeLineCap.ROUND);
        }
        p.getChildren().addAll(l1, l2);
        return p;
    }

    public static Node createO(double size, double strokeWidth) {
        Pane p = new Pane();
        p.setMinSize(size, size);
        p.setPrefSize(size, size);
        p.setMaxSize(size, size);
        double r = size * 0.32;
        Circle c = new Circle(size / 2.0, size / 2.0, r);
        c.setFill(Color.TRANSPARENT);
        c.setStroke(COLOR_O);
        c.setStrokeWidth(strokeWidth);
        p.getChildren().add(c);
        return p;
    }

    public static Node create(String symbol, double size, double strokeWidth) {
        if ("X".equalsIgnoreCase(symbol)) return createX(size, strokeWidth);
        if ("O".equalsIgnoreCase(symbol)) return createO(size, strokeWidth);
        Pane empty = new Pane();
        empty.setMinSize(size, size);
        empty.setPrefSize(size, size);
        return empty;
    }
}
