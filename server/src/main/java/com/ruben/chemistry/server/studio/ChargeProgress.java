package com.ruben.chemistry.server.studio;

/**
 * How the calculation of a session's charges is getting on.
 *
 * @param type always {@code charges.progress}
 * @param version the session version the charges are calculated from
 * @param stage {@code starting}, {@code integrals} or {@code iterating}
 * @param iteration Fock builds made so far
 * @param energy total energy so far, in hartree, or {@code null} before the first Fock build
 * @param error distance from self-consistency, or {@code null} before the first Fock build
 * @param elapsedMs milliseconds
 */
public record ChargeProgress(
        String type,
        String sessionId,
        long version,
        String requested,
        String stage,
        int iteration,
        Double energy,
        Double error,
        long elapsedMs)
{
    /** The type this message is sent as. */
    public static final String TYPE = "charges.progress";
}
