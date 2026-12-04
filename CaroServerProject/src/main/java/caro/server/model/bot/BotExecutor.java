package caro.server.model.bot;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Pool luồng tính nước đi cho bot, tách khỏi luồng {@code ClientHandler} (mục 11.2).
 * Luồng daemon để không giữ tiến trình server khi tắt.
 */
public class BotExecutor {
    private static final AtomicInteger COUNTER = new AtomicInteger();

    private static final ThreadFactory FACTORY = task -> {
        Thread t = new Thread(task, "bot-" + COUNTER.incrementAndGet());
        t.setDaemon(true);
        return t;
    };

    public static final ExecutorService POOL = Executors.newFixedThreadPool(2, FACTORY);
}
