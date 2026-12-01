package com.ruben.chemistry.server.util;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Runs a task per key once the key has been quiet for the delay. */
public final class Debouncer<K> implements AutoCloseable
{
    private final Duration delay;
    private final ScheduledExecutorService executor;
    private final Map<K, ScheduledFuture<?>> waiting = new HashMap<>();

    public Debouncer(Duration delay)
    {
        this(delay, true);
    }

    private Debouncer(Duration delay, boolean enabled)
    {
        Objects.requireNonNull(delay, "delay");
        if (delay.isNegative())
        {
            throw new IllegalArgumentException("delay cannot be negative, but was " + delay);
        }

        this.delay = delay;
        this.executor = enabled
                ? Executors.newSingleThreadScheduledExecutor(task ->
                {
                    Thread thread = new Thread(task, "debouncer");
                    thread.setDaemon(true);
                    return thread;
                })
                : null;
    }

    public static <K> Debouncer<K> disabled()
    {
        return new Debouncer<>(Duration.ZERO, false);
    }

    /** Replaces any task waiting under the key; exceptions the task throws are swallowed. */
    public void submit(K key, Runnable task)
    {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(task, "task");
        if (executor == null)
        {
            return;
        }

        synchronized (waiting)
        {
            AtomicReference<ScheduledFuture<?>> own = new AtomicReference<>();
            ScheduledFuture<?> next = executor.schedule(() ->
            {
                synchronized (waiting)
                {
                    // unless a newer task has replaced it
                    if (waiting.get(key) == own.get())
                    {
                        waiting.remove(key);
                    }
                }
                task.run();
            }, delay.toMillis(), TimeUnit.MILLISECONDS);
            own.set(next);

            ScheduledFuture<?> replaced = waiting.put(key, next);
            if (replaced != null)
            {
                replaced.cancel(false);
            }
        }
    }

    public int waiting()
    {
        synchronized (waiting)
        {
            return waiting.size();
        }
    }

    @Override
    public void close()
    {
        if (executor != null)
        {
            executor.shutdownNow();
        }
        synchronized (waiting)
        {
            waiting.clear();
        }
    }
}
