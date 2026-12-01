package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.charges.PartialChargeModel;
import com.ruben.chemistry.charges.PartialCharges;

import java.util.ArrayList;
import java.util.List;

/**
 * The partial charge of every atom of a session.
 *
 * @param type always {@code charges.result}
 * @param version the session version the charges were calculated from
 * @param requested the model the client asked for, which may differ from the one that assigned the charges
 * @param status {@code complete} or {@code failed}
 * @param model the model that assigned the charges, or {@code null} if it failed
 * @param convention what the charges mean ({@code FORMAL} where no real model applied), or {@code null} if it failed
 * @param charges per atom, in elementary charges, in atom order; empty if it failed
 * @param convergence energy and error per Fock build, in order; empty if there was no quantum calculation
 * @param elapsedMs milliseconds
 * @param message why it failed, or {@code null}
 */
public record ChargeReport(
        String type,
        String sessionId,
        long version,
        String requested,
        String status,
        String model,
        String convention,
        List<AtomCharge> charges,
        List<ScfStep> convergence,
        long elapsedMs,
        String message)
{
    /** The type this message is sent as. */
    public static final String TYPE = "charges.result";

    /**
     * One atom's partial charge.
     *
     * @param charge in elementary charges
     */
    public record AtomCharge(String id, double charge)
    {
    }

    /**
     * One Fock build of a self-consistent-field calculation.
     *
     * @param iteration counting from 1
     * @param energy total energy so far, in hartree
     * @param error root-mean-square element of the Fock-density commutator, zero at self-consistency
     */
    public record ScfStep(int iteration, double energy, double error)
    {
    }

    /**
     * Calculates the charge of every atom, with no elapsed time yet.
     *
     * @throws RuntimeException if the model cannot assign charges to this structure
     */
    public static ChargeReport of(StudioSession session, StudioSession.Described described, String requested, PartialChargeModel model)
    {
        PartialCharges charges = model.calculate(described.structure(), 0);

        List<AtomCharge> byAtom = new ArrayList<>(described.sites().size());
        for (int site = 0; site < described.sites().size(); site++)
        {
            byAtom.add(new AtomCharge(described.sites().get(site), charges.bySite().get(site)));
        }

        return new ChargeReport(TYPE, session.sessionId(), described.version(), requested, "complete", model.name(),
                charges.convention().name(), List.copyOf(byAtom), List.of(), 0, null);
    }

    /** This report with the given elapsed time. */
    public ChargeReport elapsed(long milliseconds)
    {
        return new ChargeReport(type, sessionId, version, requested, status, model, convention, charges, convergence, milliseconds, message);
    }

    /** This report with the given Fock builds, in order. */
    public ChargeReport converged(List<ScfStep> steps)
    {
        return new ChargeReport(type, sessionId, version, requested, status, model, convention, charges, List.copyOf(steps), elapsedMs, message);
    }

    /** A failed report carrying only the reason. */
    public static ChargeReport failed(StudioSession session, long version, String requested, long elapsedMs, String message)
    {
        return new ChargeReport(TYPE, session.sessionId(), version, requested, "failed", null, null, List.of(), List.of(), elapsedMs, message);
    }
}
