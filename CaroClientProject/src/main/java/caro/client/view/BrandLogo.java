package caro.client.view;

import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.StrokeLineCap;

import java.util.ArrayList;
import java.util.List;

/**
 * Logo "ô cờ 2×2": ô vuông bo góc, lưới chữ thập, X đỏ ở ô trên trái và O xanh ở ô dưới phải.
 * Vẽ trên hệ tọa độ 40×40 rồi nhân theo {@code size}; kích thước bị khóa (min = pref = max)
 * để layout cha không kéo giãn làm logo lệch.
 */
public class BrandLogo extends Pane {
    private static final double BASE = 40.0;
    private static final Color CARD = Color.web("#FFFEFA");
    private static final Color INK = Color.web("#1E2A47");
    private static final Color GRID = Color.web("#9AA6C6");

    private double size;

    public BrandLogo() {
        this(BASE);
    }

    public BrandLogo(double size) {
        getStyleClass().add("brand-logo");
        setMouseTransparent(true);
        setSize(size);
    }

    public double getSize() {
        return size;
    }

    /** Đặt cạnh logo (px) và vẽ lại; dùng được từ FXML: {@code <BrandLogo size="48"/>}. */
    public final void setSize(double size) {
        this.size = size;
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        draw();
    }

    private void draw() {
        double k = size / BASE;

        Rectangle tile = new Rectangle(1.25 * k, 1.25 * k, 37.5 * k, 37.5 * k);
        tile.setArcWidth(16 * k);
        tile.setArcHeight(16 * k);
        tile.setFill(CARD);
        tile.setStroke(INK);
        tile.setStrokeWidth(Math.max(1.0, 1.5 * k));

        Line gridV = line(20, 6.5, 20, 33.5, k, GRID, 1.4);
        Line gridH = line(6.5, 20, 33.5, 20, k, GRID, 1.4);

        Line x1 = line(8.2, 8.2, 15.3, 15.3, k, SymbolIcon.COLOR_X, 3.2);
        Line x2 = line(15.3, 8.2, 8.2, 15.3, k, SymbolIcon.COLOR_X, 3.2);

        Circle o = new Circle(28.25 * k, 28.25 * k, 4.6 * k);
        o.setFill(Color.TRANSPARENT);
        o.setStroke(SymbolIcon.COLOR_O);
        o.setStrokeWidth(3.2 * k);

        getChildren().setAll(tile, gridV, gridH, x1, x2, o);
    }

    private static Line line(double sx, double sy, double ex, double ey, double k, Color color, double width) {
        Line l = new Line(sx * k, sy * k, ex * k, ey * k);
        l.setStroke(color);
        l.setStrokeWidth(width * k);
        l.setStrokeLineCap(StrokeLineCap.ROUND);
        return l;
    }

    /** Ảnh logo nền trong suốt ở nhiều cỡ, dùng cho icon cửa sổ. Phải gọi trên FX thread. */
    public static List<Image> windowIcons() {
        List<Image> icons = new ArrayList<>();
        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        for (int s : new int[]{16, 24, 32, 48, 64, 128}) {
            BrandLogo logo = new BrandLogo(s);
            logo.resize(s, s);
            WritableImage img = new WritableImage(s, s);
            icons.add(logo.snapshot(params, img));
        }
        return icons;
    }
}
