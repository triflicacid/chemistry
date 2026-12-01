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

/** Runs a task per key only once the key has been quiet for the delay, however often it was submitted. */
public final class Debouncer<K> implements AutoCloseable
{
    private final Duration delay;
    private final ScheduledExecutorService executor;
    private final Map<K, ScheduledFuture<?>> waiting = new HashMap<>();

    /** @throws IllegalArgumentException if {@code delay} is negative */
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

    /** A debouncer that never runs anything. */
    public static <K> Debouncer<K> disabled()
    {
        return new Debouncer<>(Duration.ZERO, false);
    }

    /**
     * Schedules a task after the delay, replacing any task still waiting under the key.
     * Exceptions the task throws are swallowed, so it must handle its own failures.
     */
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
                    // a started task is no longer waiting, unless a newer one has replaced it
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

    /** The number of keys with a task waiting. */
    public int waiting()
    {
        synchronized (waiting)
        {
            return waiting.size();
        }
    }

    /** Abandons waiting tasks and stops the executor. */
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
