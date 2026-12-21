package caro.server.model.game;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Nguồn thời gian và bộ hẹn giờ của {@link GameSession}. Tách ra để test điều khiển được thời gian
 * (đồng hồ giả) thay vì chờ thật.
 */
public interface TurnClock {
    /** Thời điểm hiện tại, tính bằng mili giây (chỉ dùng để tính khoảng cách). */
    long nowMillis();

    /** Chạy {@code task} một lần sau {@code delayMillis}; trả về hàm hủy (hủy sau khi đã chạy là vô hại). */
    Runnable schedule(Runnable task, long delayMillis);

    /** Đồng hồ thật: một luồng daemon dùng chung cho mọi ván. */
    static TurnClock system() {
        return SystemClockHolder.INSTANCE;
    }

    final class SystemClockHolder {
        private SystemClockHolder() { }

        static final TurnClock INSTANCE = new TurnClock() {
            private final ScheduledThreadPoolExecutor pool = create();

            private ScheduledThreadPoolExecutor create() {
                ScheduledThreadPoolExecutor p = new ScheduledThreadPoolExecutor(1, task -> {
                    Thread t = new Thread(task, "turn-clock");
                    t.setDaemon(true);
                    return t;
                });
                p.setRemoveOnCancelPolicy(true);
                return p;
            }

            @Override public long nowMillis() { return System.currentTimeMillis(); }

            @Override public Runnable schedule(Runnable task, long delayMillis) {
                ScheduledFuture<?> f = pool.schedule(task, delayMillis, TimeUnit.MILLISECONDS);
                return () -> f.cancel(false);
            }
        };
    }
}
