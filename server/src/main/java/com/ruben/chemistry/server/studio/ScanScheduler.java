package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.charges.PartialChargeModel;
import com.ruben.chemistry.quantum.scf.ScfListener;

import java.time.Duration;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;

/** Scans the interaction energy of two of a session's molecules along a hydrogen bond. */
public final class ScanScheduler implements AutoCloseable
{
    /** How long a session must be left alone before its scan is calculated. */
    public static final Duration DEFAULT_DEBOUNCE = Duration.ofMillis(300);

    private final JobScheduler<ScanReport> jobs;
    private final Function<ScfListener, PartialChargeModel> charges;

    /** Charges come from the studio's Mulliken model. */
    public ScanScheduler(Duration debounce)
    {
        this(new JobScheduler<>(debounce), listener -> ChargeModels.create(ChargeModels.MULLIKEN, listener));
    }

    public ScanScheduler(Duration debounce, Function<ScfListener, PartialChargeModel> charges)
    {
        this(new JobScheduler<>(debounce), Objects.requireNonNull(charges, "charges"));
    }

    private ScanScheduler(JobScheduler<ScanReport> jobs, Function<ScfListener, PartialChargeModel> charges)
    {
        this.jobs = jobs;
        this.charges = charges;
    }

    /** Requests a scan; {@code deliver} is called from another thread only if the result is current. */
    public void schedule(StudioSession session, Consumer<ScanReport> deliver)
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
                    return ScanReport.of(session, described, model).elapsed(run.elapsedMs());
                },
                (described, elapsedMs, message) -> ScanReport.failed(session, described.version(), elapsedMs, message),
                deliver);
    }

    @Override
    public void close()
    {
        jobs.close();
    }
}
