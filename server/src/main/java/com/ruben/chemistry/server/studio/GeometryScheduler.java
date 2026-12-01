package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.server.util.Debouncer;

import java.time.Duration;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/** Examines how strained a session's geometry is, debounced so a drag does not trigger it on every patch. */
public final class GeometryScheduler implements AutoCloseable
{
    /** How long a session must be left alone before its geometry is examined. */
    public static final Duration DEFAULT_DEBOUNCE = Duration.ofMillis(250);

    private final Debouncer<String> debouncer;
    private final BiFunction<StudioSession, StudioSession.Snapshot, GeometryReport> calculator;

    public GeometryScheduler(Duration debounce)
    {
        this(new Debouncer<>(debounce), GeometryReport::of);
    }

    GeometryScheduler(Duration debounce, BiFunction<StudioSession, StudioSession.Snapshot, GeometryReport> calculator)
    {
        this(new Debouncer<>(debounce), calculator);
    }

    private GeometryScheduler(Debouncer<String> debouncer, BiFunction<StudioSession, StudioSession.Snapshot, GeometryReport> calculator)
    {
        this.debouncer = debouncer;
        this.calculator = calculator;
    }

    /** A scheduler that never examines anything. */
    public static GeometryScheduler disabled()
    {
        return new GeometryScheduler(Debouncer.disabled(), GeometryReport::of);
    }

    /**
     * Schedules an examination of the session's geometry.
     *
     * @param deliver called from another thread only if the session is still at the version it was made from
     */
    public void schedule(StudioSession session, Consumer<GeometryReport> deliver)
    {
        debouncer.submit(session.sessionId(), () -> run(session, deliver));
    }

    /** Stops examining anything, and abandons what is waiting. */
    @Override
    public void close()
    {
        debouncer.close();
    }

    private void run(StudioSession session, Consumer<GeometryReport> deliver)
    {
        StudioSession.Snapshot snapshot = session.snapshot();

        GeometryReport report;
        try
        {
            report = calculator.apply(session, snapshot);
        }
        catch (RuntimeException failure)
        {
            report = GeometryReport.failed(session, snapshot.version(), String.valueOf(failure.getMessage()));
        }

        if (session.version() == snapshot.version())
        {
            deliver.accept(report);
        }
    }
}
