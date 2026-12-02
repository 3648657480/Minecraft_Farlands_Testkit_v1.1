package com.farlands.g1.worldgen;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public final class GlobalWorldGenExecutors {
    public static final boolean ENABLED = Boolean.parseBoolean(
            System.getProperty("farlands.worldgen.parallel", "false"));
    public static final int PARALLELISM = Math.max(2, Runtime.getRuntime().availableProcessors() / 2);

    private GlobalWorldGenExecutors() {
    }

    public static void execute(Runnable task) {
        Pool.EXECUTOR.execute(task);
    }

    private static final class Pool {
        private static final AtomicInteger NEXT_WORKER = new AtomicInteger();
        private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(PARALLELISM, task -> {
            Thread worker = new Thread(task, "farlands-worldgen-" + NEXT_WORKER.getAndIncrement());
            worker.setDaemon(true);
            worker.setPriority(Thread.NORM_PRIORITY - 1);
            return worker;
        });
    }
}
