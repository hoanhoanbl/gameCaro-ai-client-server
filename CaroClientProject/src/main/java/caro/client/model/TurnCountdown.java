package caro.client.model;

import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.ReadOnlyIntegerWrapper;

/**
 * Đồng hồ đếm ngược của lượt hiện tại, chỉ để hiển thị. Không tự chạy: controller gọi {@link #tick()} mỗi giây;
 * giá trị được đặt lại bằng {@link #start(int)} theo {@code TURN_TIMER} của server (hoặc theo {@code LocalGame}).
 */
public class TurnCountdown {
    private final ReadOnlyIntegerWrapper secondsLeft = new ReadOnlyIntegerWrapper(0);
    private final ReadOnlyBooleanWrapper running = new ReadOnlyBooleanWrapper(false);

    public ReadOnlyIntegerProperty secondsLeftProperty() { return secondsLeft.getReadOnlyProperty(); }
    public ReadOnlyBooleanProperty runningProperty() { return running.getReadOnlyProperty(); }
    public int getSecondsLeft() { return secondsLeft.get(); }
    public boolean isRunning() { return running.get(); }

    /** Bắt đầu (hoặc đặt lại) đếm ngược từ {@code seconds} giây (âm coi như 0). */
    public void start(int seconds) {
        secondsLeft.set(Math.max(0, seconds));
        running.set(true);
    }

    /** Dừng hẳn (ván kết thúc hoặc chưa bắt đầu). */
    public void stop() {
        running.set(false);
        secondsLeft.set(0);
    }

    /** Trừ một giây nếu đang chạy; dừng ở 0 (server mới là bên quyết định hết giờ). */
    public void tick() {
        if (running.get() && secondsLeft.get() > 0) secondsLeft.set(secondsLeft.get() - 1);
    }

    /** Nhãn hiển thị, ví dụ {@code "⏱ 25 giây"}; rỗng khi không chạy. */
    public String text() {
        return running.get() ? "⏱ " + secondsLeft.get() + " giây" : "";
    }
}
