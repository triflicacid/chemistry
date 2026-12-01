package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.charges.PartialChargeModel;
import com.ruben.chemistry.quantum.scf.ScfListener;

import java.time.Duration;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Calculates a session's forces on a debounced {@link JobScheduler}, since each molecule's charges come from a quantum calculation.
 */
public final class ForceScheduler implements AutoCloseable
{
    /** How long a session must be left alone before its forces are calculated. */
    public static final Duration DEFAULT_DEBOUNCE = Duration.ofMillis(300);

    private final JobScheduler<ForceReport> jobs;
    private final Function<ScfListener, PartialChargeModel> charges;

    /** Assigns each molecule's charges with the studio's automatic Hartree-Fock model. */
    public ForceScheduler(Duration debounce)
    {
        this(new JobScheduler<>(debounce), listener -> ChargeModels.create(ChargeModels.MULLIKEN, listener));
    }

    /** Assigns each molecule's charges with a model made by {@code charges}, given a listener for its progress. */
    public ForceScheduler(Duration debounce, Function<ScfListener, PartialChargeModel> charges)
    {
        this(new JobScheduler<>(debounce), Objects.requireNonNull(charges, "charges"));
    }

    private ForceScheduler(JobScheduler<ForceReport> jobs, Function<ScfListener, PartialChargeModel> charges)
    {
        this.jobs = jobs;
        this.charges = charges;
    }

    /** A scheduler that never calculates anything. */
    public static ForceScheduler disabled()
    {
        return new ForceScheduler(JobScheduler.disabled(), listener -> ChargeModels.create(ChargeModels.MULLIKEN, listener));
    }

    /**
     * Schedules a session's forces, replacing any waiting request and abandoning any calculation under way.
     *
     * @param deliver called from another thread only if the result is current
     */
    public void schedule(StudioSession session, Consumer<ForceReport> deliver)
    {
        jobs.schedule(session,
                (described, run) ->
                {
                    PartialChargeModel model = charges.apply(new ScfListener()
                    {
                        @Override
                        public void stage(String stage)
                        {
                            run.check();
                        }

                        @Override
                        public void iteration(int iteration, double energy, double error)
                        {
                            run.check();
                        }
                    });
                    return ForceReport.of(session, described, model).elapsed(run.elapsedMs());
                },
                (described, elapsedMs, message) -> ForceReport.failed(session, described.version(), elapsedMs, message),
                deliver);
    }

    /** Stops calculating anything, and abandons what is waiting. */
    @Override
    public void close()
    {
        jobs.close();
    }
}
