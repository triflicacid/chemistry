package com.ruben.chemistry.quantum.scf;

import com.ruben.chemistry.quantum.linalg.Matrix;

/**
 * The outcome of a restricted open-shell Hartree-Fock calculation.
 *
 * <p>The orbitals fall into closed (doubly occupied), open (spin-up only) and virtual groups, in that order down the columns of {@code coefficients}.
 *
 * @param converged whether both convergence tests were met within the iteration limit
 * @param iterations the number of Fock builds made
 * @param totalEnergy electronic plus nuclear repulsion energy, in hartree
 * @param electronicEnergy the energy of the electrons in the field of the nuclei, in hartree
 * @param nuclearRepulsion the repulsion between the point charges, in hartree
 * @param orbitalEnergies the eigenvalues of the effective Fock operator in ascending order, in hartree
 * @param coefficients the molecular orbitals as columns over the basis functions, in the order of the energies
 * @param alphaDensity the sum over the closed and open orbitals of {@code c c^T}
 * @param betaDensity the sum over the closed orbitals of {@code c c^T}
 */
public record RestrictedOpenShellScfResult(
        boolean converged,
        int iterations,
        double totalEnergy,
        double electronicEnergy,
        double nuclearRepulsion,
        int alphaElectrons,
        int betaElectrons,
        double[] orbitalEnergies,
        Matrix coefficients,
        Matrix alphaDensity,
        Matrix betaDensity,
        Matrix overlap) implements SpinDensities
{
    public int closedOrbitals()
    {
        return betaElectrons;
    }

    public int openOrbitals()
    {
        return alphaElectrons - betaElectrons;
    }
}
