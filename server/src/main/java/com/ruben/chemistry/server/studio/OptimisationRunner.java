package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.space.Structure3D;
import com.ruben.chemistry.space.StructureFixer;
import com.ruben.chemistry.space.Vec3;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Relaxes a session's geometry in the background, one optimisation per session, dropping it if the session moves on or it is stopped. */
public final class OptimisationRunner implements AutoCloseable
{
    /** Status: atoms moved and the change was applied as one edit. */
    public static final String COMPLETE = "complete";

    /** Status: nothing worth moving. */
    public static final String UNCHANGED = "unchanged";

    /** Status: no relaxed structure was reached; nothing changed. */
    public static final String FAILED = "failed";

    /** Status: stopped or overtaken by an edit; nothing changed. */
    public static final String CANCELLED = "cancelled";

    /** The least time between progress reports. */
    public static final Duration PROGRESS_INTERVAL = Duration.ofMillis(100);

    /** The relaxation step, replaceable in tests. */
    @FunctionalInterface
    interface Fixer
    {
        StructureFixer.Fixed fix(Structure3D structure, StructureFixer.Constraints constraints, StructureFixer.Options options, StructureFixer.Progress progress);
    }

    /** One optimisation under way. */
    public static final class Operation
    {
        private final String id;
        private final String sessionId;
        private final long version;
        private volatile String cancelledBecause;

        private Operation(String id, String sessionId, long version)
        {
            this.id = id;
            this.sessionId = sessionId;
            this.version = version;
        }

        public String id()
        {
            return id;
        }

        public String sessionId()
        {
            return sessionId;
        }

        public long version()
        {
            return version;
        }

        /** Asks it to stop at its next step; only the first reason is kept. */
        public synchronized void cancel(String reason)
        {
            if (cancelledBecause == null)
            {
                cancelledBecause = reason;
            }
        }

        public boolean cancelled()
        {
            return cancelledBecause != null;
        }
    }

    /**
     * How an optimisation ended.
     *
     * @param status {@link #COMPLETE}, {@link #UNCHANGED}, {@link #FAILED} or {@link #CANCELLED}
     * @param moved new position of each atom that moved; empty unless {@link #COMPLETE}
     * @param strainBefore {@link GeometryReport} strain before; {@code null} if not reached or not examinable
     * @param strainAfter strain after; {@code null} under the same conditions
     * @param message why it failed or was cancelled, otherwise {@code null}
     * @param history the minimised value at each step from the start; empty if it never began
     */
    public record Result(
            String status,
            long version,
            Map<String, Vec3> moved,
            Double strainBefore,
            Double strainAfter,
            int iterations,
            List<String> warnings,
            String message,
            List<Step> history)
    {
        Result withHistory(List<Step> steps)
        {
            return new Result(status, version, moved, strainBefore, strainAfter, iterations, warnings, message, List.copyOf(steps));
        }
    }

    /**
     * One step of an optimisation.
     *
     * @param iteration steps taken; zero for the starting geometry
     * @param energy the minimised value, unitless
     */
    public record Step(int iteration, double energy)
    {
    }

    /** Told what becomes of an optimisation, from the thread running it. */
    public interface Listener
    {
        /** {@code energy} is the minimised value, unitless. */
        void progress(Operation operation, int iteration, double energy);

        /** Told once, last, after the optimisation is no longer running and any change has been applied. */
        void finished(Operation operation, Result result);
    }

    private final Map<String, Operation> running = new ConcurrentHashMap<>();
    private final ExecutorService executor;
    private final Fixer fixer;
    private final long progressNanos;

    public OptimisationRunner()
    {
        this(StructureFixer::fix, PROGRESS_INTERVAL);
    }

    OptimisationRunner(Fixer fixer, Duration progressInterval)
    {
        this.fixer = fixer;
        this.progressNanos = progressInterval.toNanos();
        this.executor = Executors.newCachedThreadPool(task ->
        {
            Thread thread = new Thread(task, "studio-optimise");
            thread.setDaemon(true);
            return thread;
        });
    }

    /**
     * Starts optimising a session's geometry as it is now.
     *
     * @throws StudioEditException with {@code BUSY} if the session is already being optimised or has an edit in progress
     */
    public Operation start(StudioSession session, Listener listener)
    {
        if (running.containsKey(session.sessionId()))
        {
            throw new StudioEditException("BUSY", "This structure is already being optimised");
        }

        StudioSession.OptimisationInput input = session.beginOptimisation();
        Operation operation = new Operation(UUID.randomUUID().toString(), session.sessionId(), input.version());
        if (running.putIfAbsent(session.sessionId(), operation) != null)
        {
            throw new StudioEditException("BUSY", "This structure is already being optimised");
        }

        executor.execute(() -> run(session, operation, input, listener));
        return operation;
    }

    /** Asks a session's optimisation to stop; returns whether it had one. */
    public boolean cancel(String sessionId, String reason)
    {
        Operation operation = running.get(sessionId);
        if (operation == null)
        {
            return false;
        }

        operation.cancel(reason);
        return true;
    }

    /** Drops the session's optimisation if the session has changed since it was made. */
    public void supersede(StudioSession session)
    {
        Operation operation = running.get(session.sessionId());
        if (operation != null && operation.version() != session.version())
        {
            operation.cancel("The structure was edited, so the optimisation was dropped");
        }
    }

    public Optional<Operation> runningFor(String sessionId)
    {
        return Optional.ofNullable(running.get(sessionId));
    }

    /** Stops every optimisation. */
    @Override
    public void close()
    {
        running.values().forEach(operation -> operation.cancel("The server is shutting down"));
        executor.shutdownNow();
    }

    private void run(StudioSession session, Operation operation, StudioSession.OptimisationInput input, Listener listener)
    {
        int[] reached = {0};
        long[] told = {0};
        List<Step> history = new ArrayList<>();
        StructureFixer.Progress progress = (iteration, energy) ->
        {
            reached[0] = iteration;
            if (operation.cancelled())
            {
                return false;
            }

            // every step is kept; the listener hears only as many as can be read
            history.add(new Step(iteration, energy));

            long now = System.nanoTime();
            if (iteration == 0 || now - told[0] >= progressNanos)
            {
                told[0] = now;
                listener.progress(operation, iteration, energy);
            }
            return true;
        };

        Result result;
        try
        {
            result = conclude(session, operation, input, progress, reached);
        }
        catch (RuntimeException failure)
        {
            result = operation.cancelled()
                    ? cancelled(session, operation, reached[0])
                    : new Result(FAILED, session.version(), Map.of(), null, null, reached[0], List.of(), String.valueOf(failure.getMessage()), List.of());
        }

        running.remove(session.sessionId(), operation);
        listener.finished(operation, result.withHistory(history));
    }

    private Result conclude(StudioSession session, Operation operation, StudioSession.OptimisationInput input, StructureFixer.Progress progress, int[] reached)
    {
        StructureFixer.Constraints constraints = StructureFixer.Constraints.NONE;
        for (int site : input.lockedSites())
        {
            constraints = constraints.pinningSite(site);
        }

        StructureFixer.Fixed fixed = fixer.fix(input.structure(), constraints, StructureFixer.Options.DEFAULT, progress);
        if (operation.cancelled())
        {
            return cancelled(session, operation, reached[0]);
        }

        StructureFixer.Report report = fixed.reports().getFirst();
        List<String> warnings = new ArrayList<>(report.conflicts());
        report.unread().forEach(issue -> warnings.add(issue.message()));

        return switch (report.outcome())
        {
            case FAILED -> new Result(FAILED, session.version(), Map.of(), null, null, reached[0], warnings,
                    "The structure could not be relaxed without changing its stereochemistry", List.of());
            case UNCHANGED -> unchanged(session, input, warnings, reached[0]);
            case FIXED -> apply(session, operation, input, fixed, warnings, reached[0]);
        };
    }

    private Result apply(StudioSession session, Operation operation, StudioSession.OptimisationInput input, StructureFixer.Fixed fixed,
            List<String> warnings, int iterations)
    {
        List<Vec3> relaxed = fixed.structure().conformers().getFirst().positions();
        Map<String, Vec3> positions = new LinkedHashMap<>();
        for (int site = 0; site < input.sites().size(); site++)
        {
            positions.put(input.sites().get(site), relaxed.get(site));
        }

        Optional<StudioSession.Applied> applied = session.optimised(input.version(), positions);
        if (applied.isEmpty())
        {
            operation.cancel("The structure was edited, so the optimisation was dropped");
            return cancelled(session, operation, iterations);
        }

        if (applied.get().moved().isEmpty())
        {
            return unchanged(session, input, warnings, iterations);
        }

        Map<String, Vec3> before = before(input);
        Map<String, Vec3> after = new LinkedHashMap<>(before);
        after.putAll(applied.get().moved());
        return new Result(COMPLETE, applied.get().version(), applied.get().moved(), strain(session, before), strain(session, after), iterations, warnings, null, List.of());
    }

    private Result unchanged(StudioSession session, StudioSession.OptimisationInput input, List<String> warnings, int iterations)
    {
        Double strain = strain(session, before(input));
        return new Result(UNCHANGED, session.version(), Map.of(), strain, strain, iterations, warnings, null, List.of());
    }

    private static Map<String, Vec3> before(StudioSession.OptimisationInput input)
    {
        Map<String, Vec3> positions = new LinkedHashMap<>();
        List<Vec3> started = input.structure().conformers().getFirst().positions();
        for (int site = 0; site < input.sites().size(); site++)
        {
            positions.put(input.sites().get(site), started.get(site));
        }
        return positions;
    }

    /**
     * Measures strain as the client's figure does; returns {@code null} if the geometry cannot be examined, since that
     * must not undo an optimisation already applied.
     */
    private static Double strain(StudioSession session, Map<String, Vec3> positions)
    {
        try
        {
            List<Vec3> ordered = session.molecule().atoms().stream().map(atom -> positions.get(session.atomId(atom))).toList();
            return GeometryReport.of(session, new StudioSession.Snapshot(session.version(), ordered)).strain();
        }
        catch (RuntimeException unexaminable)
        {
            return null;
        }
    }

    private Result cancelled(StudioSession session, Operation operation, int iterations)
    {
        return new Result(CANCELLED, session.version(), Map.of(), null, null, iterations, List.of(), operation.cancelledBecause, List.of());
    }
}
