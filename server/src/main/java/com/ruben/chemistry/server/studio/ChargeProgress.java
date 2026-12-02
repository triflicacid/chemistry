package com.ruben.chemistry.server.studio;

/**
 * Progress of a charge calculation.
 *
 * @param stage {@code starting}, {@code integrals} or {@code iterating}
 * @param energy in hartree, or {@code null} before the first Fock build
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
    public static final String TYPE = "charges.progress";
}
