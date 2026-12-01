package com.ruben.chemistry.server.studio;

/**
 * The outcome of a Hartree-Fock calculation.
 *
 * @param fragment an atom of the molecule, or {@code null} for the whole session
 * @param model {@code rhf}, {@code uhf} or {@code rohf}
 * @param electrons number treated explicitly
 * @param energy in hartree
 * @param elapsedMs milliseconds
 */
public record CalculationReport(
        String type,
        String sessionId,
        long version,
        String fragment,
        String model,
        int multiplicity,
        int electrons,
        int iterations,
        double energy,
        long elapsedMs)
{
    public static final String TYPE = "calculation.result";

    public static CalculationReport of(StudioSession session, long version, String fragment, String model, int multiplicity, int electrons, int iterations, double energy, long elapsedMs)
    {
        return new CalculationReport(TYPE, session.sessionId(), version, fragment, model, multiplicity, electrons, iterations, energy, elapsedMs);
    }
}
