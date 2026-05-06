package com.example;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class RetryScheduler {

    private final PeerNode node;
    private final AppConfig config;
    private ScheduledExecutorService executor;

    public RetryScheduler(PeerNode node, AppConfig config) {
        this.node = node;
        this.config = config;
    }

    public void start() {
        if (executor != null) {
            return;
        }

        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "offline-retry-scheduler");
            thread.setDaemon(true);
            return thread;
        });

        int interval = Math.max(1, config.offlineRetryIntervalSeconds);
        executor.scheduleAtFixedRate(node::retryPendingMessagesForOnlinePeers, interval, interval, TimeUnit.SECONDS);
    }

    public void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }
}
