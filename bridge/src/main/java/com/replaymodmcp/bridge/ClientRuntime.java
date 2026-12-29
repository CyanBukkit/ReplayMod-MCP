package com.replaymodmcp.bridge;

import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Client-thread queue and frame counter. Loader entrypoints call {@link #onClientTick()}
 * and {@link #onRenderFrame()} when they can. Work runs on the Minecraft client
 * thread only while that thread is not holding the scheduled-task queue lock.
 * ReplayMod's packet seek throws or stalls if it runs while that lock is held.
 */
public final class ClientRuntime {
    public interface Scheduler {
        void execute(Runnable runnable);
        boolean isClientThread();
        boolean taskQueueLocked();
    }

    private static final ConcurrentLinkedQueue<Task<?>> QUEUE = new ConcurrentLinkedQueue<Task<?>>();
    private static final AtomicInteger FRAMES = new AtomicInteger();
    private static final AtomicInteger TICKS = new AtomicInteger();
    private static volatile boolean started;
    private static volatile Thread pump;
    private static volatile Scheduler scheduler;

    private ClientRuntime() {}

    public static void setScheduler(Scheduler value) {
        scheduler = value;
    }

    public static synchronized void start() {
        if (started) {
            return;
        }
        started = true;
        pump = new Thread(new Runnable() {
            @Override
            public void run() {
                while (started) {
                    try {
                        requestDrain();
                        Thread.sleep(20L);
                    } catch (InterruptedException e) {
                        return;
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "replaymod-mcp-client-pump");
        pump.setDaemon(true);
        pump.start();
    }

    public static synchronized void resetForTests() {
        started = false;
        if (pump != null) {
            pump.interrupt();
            pump = null;
        }
        QUEUE.clear();
        scheduler = null;
        FRAMES.set(0);
        TICKS.set(0);
    }

    public static void onClientTick() {
        TICKS.incrementAndGet();
        flushDeferred();
        drain();
    }

    public static void onRenderFrame() {
        FRAMES.incrementAndGet();
        flushDeferred();
        drain();
    }

    private static void flushDeferred() {
        Scheduler current = scheduler;
        if (current instanceof FlushableScheduler) {
            ((FlushableScheduler) current).flushDeferred();
        }
    }

    public interface FlushableScheduler extends Scheduler {
        void flushDeferred();
    }

    public static int frameCount() {
        return FRAMES.get();
    }

    public static int tickCount() {
        return TICKS.get();
    }

    public static boolean isClientThread() {
        Scheduler current = scheduler;
        if (current != null) {
            return current.isClientThread();
        }
        return Thread.currentThread() == pump;
    }

    public static boolean taskQueueLocked() {
        Scheduler current = scheduler;
        return current != null && current.taskQueueLocked();
    }

    /**
     * Queue work for the Minecraft client thread and return immediately.
     * Used to start a blocking ReplayMod render without waiting on the MCP thread.
     */
    public static void runLater(final Runnable runnable) {
        QUEUE.add(new Task<Void>(new Callable<Void>() {
            @Override
            public Void call() {
                runnable.run();
                return null;
            }
        }));
        requestDrain();
    }

    public static <T> T call(final Callable<T> callable, long timeoutMs) throws Exception {
        if (isClientThread() && !taskQueueLocked()) {
            return callable.call();
        }
        final Task<T> task = new Task<T>(callable);
        QUEUE.add(task);
        requestDrain();
        if (!task.done.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            throw new GameBridge.BridgeException("Timed out waiting for the Minecraft client thread");
        }
        if (task.error.get() != null) {
            Throwable error = task.error.get();
            if (error instanceof Exception) {
                throw (Exception) error;
            }
            throw new RuntimeException(error);
        }
        return task.result.get();
    }

    public static void drain() {
        if (taskQueueLocked()) {
            return;
        }
        Task<?> task;
        while ((task = QUEUE.poll()) != null) {
            if (taskQueueLocked()) {
                QUEUE.add(task);
                return;
            }
            task.run();
        }
    }

    private static void requestDrain() {
        Scheduler current = scheduler;
        if (current == null) {
            if (isClientThread() && !taskQueueLocked()) {
                drainUnlocked();
            }
            return;
        }
        current.execute(new Runnable() {
            @Override
            public void run() {
                drain();
            }
        });
    }

    private static void drainUnlocked() {
        Task<?> task;
        while ((task = QUEUE.poll()) != null) {
            task.run();
        }
    }

    private static final class Task<T> {
        final Callable<T> callable;
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicReference<T> result = new AtomicReference<T>();
        final AtomicReference<Throwable> error = new AtomicReference<Throwable>();

        Task(Callable<T> callable) {
            this.callable = callable;
        }

        void run() {
            try {
                result.set(callable.call());
            } catch (Throwable t) {
                error.set(t);
            } finally {
                done.countDown();
            }
        }
    }
}
