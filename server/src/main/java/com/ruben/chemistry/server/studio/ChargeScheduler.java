package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.charges.PartialChargeModel;
import com.ruben.chemistry.quantum.scf.ScfListener;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Calculates a session's partial charges on a debounced {@link JobScheduler}, reporting progress.
 */
public final class ChargeScheduler implements AutoCloseable
{
    /** How long a session must be left alone before its charges are calculated. */
    public static final Duration DEFAULT_DEBOUNCE = Duration.ofMillis(300);

    /** The least time between two iteration progress reports. */
    public static final Duration PROGRESS_INTERVAL = Duration.ofMillis(100);

    /** Makes the model a client asked for. */
    @FunctionalInterface
    public interface Models
    {
        /**
         * Makes the model with the given name.
         *
         * @throws IllegalArgumentException if there is no model of that name
         */
        PartialChargeModel create(String id, ScfListener listener);

        /**
         * Makes the model with the given name and spin.
         *
         * @param multiplicity spin multiplicity, or {@code null} for the lowest the electron count allows
         * @throws IllegalArgumentException if there is no model of that name
         */
        default PartialChargeModel create(String id, Integer multiplicity, ScfListener listener)
        {
            return create(id, listener);
        }
    }

    /** The {@link ChargeModels}. */
    private static final class Standard implements Models
    {
        @Override
        public PartialChargeModel create(String id, ScfListener listener)
        {
            return ChargeModels.create(id, listener);
        }

        @Override
        public PartialChargeModel create(String id, Integer multiplicity, ScfListener listener)
        {
            return ChargeModels.create(id, multiplicity, listener);
        }
    }

    private final JobScheduler<ChargeReport> jobs;
    private final Models models;

    /** Assigns charges with the models of {@link ChargeModels}. */
    public ChargeScheduler(Duration debounce)
    {
        this(new JobScheduler<>(debounce), new Standard());
    }

    public ChargeScheduler(Duration debounce, Models models)
    {
        this(new JobScheduler<>(debounce), Objects.requireNonNull(models, "models"));
    }

    /** Assigns every request's charges with {@code model}, whatever it asks for. */
    public ChargeScheduler(Duration debounce, PartialChargeModel model)
    {
        this(debounce, only(model));
    }

    private ChargeScheduler(JobScheduler<ChargeReport> jobs, Models models)
    {
        this.jobs = jobs;
        this.models = models;
    }

    private static Models only(PartialChargeModel model)
    {
        Objects.requireNonNull(model, "model");
        return (id, listener) -> model;
    }

    /** A scheduler that never calculates anything. */
    public static ChargeScheduler disabled()
    {
        return new ChargeScheduler(JobScheduler.disabled(), new Standard());
    }

    /**
     * Schedules a session's charges, replacing any waiting request and abandoning any calculation under way.
     *
     * @param progress called from another thread while the result is current
     * @param deliver called from another thread only if the result is current
     */
    public void schedule(StudioSession session, String requested, Consumer<ChargeProgress> progress, Consumer<ChargeReport> deliver)
    {
        schedule(session, requested, null, progress, deliver);
    }

    /**
     * Schedules a session's charges at the given spin.
     *
     * @param multiplicity spin multiplicity, or {@code null} for the lowest the electron count allows
     * @param progress called from another thread while the result is current
     * @param deliver called from another thread only if the result is current
     */
    public void schedule(StudioSession session, String requested, Integer multiplicity, Consumer<ChargeProgress> progress, Consumer<ChargeReport> deliver)
    {
        jobs.schedule(session,
                (described, run) ->
                {
                    Pace pace = new Pace(session, described, requested, progress, run);
                    // every Fock build is kept, but progress is throttled
                    List<ChargeReport.ScfStep> steps = new ArrayList<>();
                    pace.stage("starting");
                    PartialChargeModel model = models.create(requested, multiplicity, new ScfListener()
                    {
                        @Override
                        public void stage(String stage)
                        {
                            run.check();
                            pace.stage(stage);
                        }

                        @Override
                        public void iteration(int iteration, double energy, double error)
                        {
                            run.check();
                            if (iteration == 1)
                            {
                                // the count starts again from 1 when a second calculation begins, which replaces the first
                                steps.clear();
                            }
                            steps.add(new ChargeReport.ScfStep(iteration, energy, error));
                            pace.iteration(iteration, energy, error);
                        }
                    });
                    return ChargeReport.of(session, described, requested, model).converged(steps).elapsed(run.elapsedMs());
                },
                (described, elapsedMs, message) -> ChargeReport.failed(session, described.version(), requested, elapsedMs, message),
                deliver);
    }

    /** Stops calculating anything, and abandons what is waiting. */
    @Override
    public void close()
    {
        jobs.close();
    }

    /** Reports progress, dropping iterations that come faster than {@link #PROGRESS_INTERVAL}. */
    private static final class Pace
    {
        private final StudioSession session;
        private final StudioSession.Described described;
        private final String requested;
        private final Consumer<ChargeProgress> progress;
        private final JobScheduler.Run run;
        private String stage = "starting";
        private long last;

        private Pace(StudioSession session, StudioSession.Described described, String requested, Consumer<ChargeProgress> progress, JobScheduler.Run run)
        {
            this.session = session;
            this.described = described;
            this.requested = requested;
            this.progress = progress;
            this.run = run;
        }

        /** A change of stage is always reported. */
        void stage(String next)
        {
            stage = next;
            send(0, null, null);
        }

        /** An iteration is reported if enough time has passed since the last report. */
        void iteration(int iteration, double energy, double error)
        {
            if (System.nanoTime() - last >= PROGRESS_INTERVAL.toNanos())
            {
                send(iteration, energy, error);
            }
        }

        private void send(int iteration, Double energy, Double error)
        {
            last = System.nanoTime();
            progress.accept(new ChargeProgress(ChargeProgress.TYPE, session.sessionId(), described.version(), requested, stage,
                    iteration, energy, error, run.elapsedMs()));
        }
    }
}
