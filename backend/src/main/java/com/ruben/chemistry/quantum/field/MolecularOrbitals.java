package com.ruben.chemistry.quantum.field;

import com.ruben.chemistry.quantum.basis.BasisSet;
import com.ruben.chemistry.quantum.integrals.PointCharge;
import com.ruben.chemistry.quantum.linalg.Matrix;
import com.ruben.chemistry.quantum.population.RhfMullikenCharges;
import com.ruben.chemistry.quantum.population.RohfMullikenCharges;
import com.ruben.chemistry.quantum.population.UhfMullikenCharges;
import com.ruben.chemistry.quantum.scf.RestrictedOpenShellScfResult;
import com.ruben.chemistry.quantum.scf.UnrestrictedScfResult;

import java.util.List;

/**
 * The molecular orbitals of a Hartree-Fock calculation of any kind.
 * <p>
 * Restricted and restricted open-shell calculations have one set of orbitals for both spins, unrestricted ones a set for each.
 *
 * @param basis the basis functions placed on the molecule, in bohr
 * @param overlap the basis function overlap matrix
 * @param density the total (both spins) density matrix over the basis functions
 * @param nuclei the point charges the electrons see, effective charges where a core potential applies, in bohr
 * @param channels one set of orbitals, or two for an unrestricted calculation with spin up first
 * @param totalEnergy in hartree
 * @param iterations the number of Fock builds
 */
public record MolecularOrbitals(BasisSet basis, Matrix overlap, Matrix density, List<PointCharge> nuclei, List<Channel> channels, double totalEnergy, int iterations)
{
    /** The name of the one set of orbitals both spins share. */
    public static final String RESTRICTED = "restricted";

    /** The name of the set of spin-up orbitals of an unrestricted calculation. */
    public static final String ALPHA = "alpha";

    /** The name of the set of spin-down orbitals of an unrestricted calculation. */
    public static final String BETA = "beta";

    public MolecularOrbitals
    {
        channels = List.copyOf(channels);
    }

    /**
     * One set of orbitals.
     *
     * @param spin {@link #RESTRICTED}, {@link #ALPHA} or {@link #BETA}
     * @param energies in ascending order, in hartree
     * @param coefficients the orbitals as columns over the basis functions, in the order of the energies
     * @param occupancy electrons per orbital: two, one or none
     */
    public record Channel(String spin, double[] energies, Matrix coefficients, int[] occupancy)
    {
        /** Returns the index of the highest occupied orbital, or -1 if none is. */
        public int homo()
        {
            int homo = -1;
            for (int index = 0; index < occupancy.length; index++)
            {
                if (occupancy[index] > 0)
                {
                    homo = index;
                }
            }
            return homo;
        }
    }

    /** Returns the orbitals of a closed-shell restricted calculation, the lowest ones filled twice. */
    public static MolecularOrbitals of(RhfMullikenCharges.Calculation calculation)
    {
        var result = calculation.result();
        int electrons = (int) Math.round(result.density().times(result.overlap()).trace());
        int[] occupancy = new int[result.orbitalEnergies().length];
        for (int index = 0; index < electrons / 2; index++)
        {
            occupancy[index] = 2;
        }
        return new MolecularOrbitals(calculation.basis(), result.overlap(), result.density(), calculation.nuclei(), List.of(new Channel(RESTRICTED, result.orbitalEnergies(), result.coefficients(), occupancy)),
                result.totalEnergy(), result.iterations());
    }

    /** Returns the orbitals of an unrestricted calculation, a set for each spin. */
    public static MolecularOrbitals of(UhfMullikenCharges.Calculation calculation)
    {
        UnrestrictedScfResult result = calculation.result();
        return new MolecularOrbitals(calculation.basis(), result.overlap(), result.alphaDensity().plus(result.betaDensity()), calculation.nuclei(),
                List.of(
                        new Channel(ALPHA, result.alphaOrbitalEnergies(), result.alphaCoefficients(), filled(result.alphaOrbitalEnergies().length, 0, result.alphaElectrons())),
                        new Channel(BETA, result.betaOrbitalEnergies(), result.betaCoefficients(), filled(result.betaOrbitalEnergies().length, 0, result.betaElectrons()))),
                result.totalEnergy(), result.iterations());
    }

    /** Returns the one set of orbitals of a restricted open-shell calculation: closed hold two electrons, open one, the rest none. */
    public static MolecularOrbitals of(RohfMullikenCharges.Calculation calculation)
    {
        RestrictedOpenShellScfResult result = calculation.result();
        int[] occupancy = new int[result.orbitalEnergies().length];
        for (int index = 0; index < result.alphaElectrons(); index++)
        {
            occupancy[index] = index < result.closedOrbitals() ? 2 : 1;
        }
        return new MolecularOrbitals(calculation.basis(), result.overlap(), result.alphaDensity().plus(result.betaDensity()), calculation.nuclei(),
                List.of(new Channel(RESTRICTED, result.orbitalEnergies(), result.coefficients(), occupancy)),
                result.totalEnergy(), result.iterations());
    }

    /** Returns the spin-density matrix (spin up less spin down) over the basis functions, zero for closed shells. */
    public Matrix spinDensity()
    {
        int size = density.rows();
        Matrix spin = new Matrix(size, size);
        for (Channel channel : channels)
        {
            for (int orbital = 0; orbital < channel.occupancy().length; orbital++)
            {
                int held = channel.occupancy()[orbital];
                double weight = switch (channel.spin())
                {
                    case ALPHA -> held;
                    case BETA -> -held;
                    default -> held == 1 ? 1 : 0;
                };
                if (weight == 0.0)
                {
                    continue;
                }

                double[] column = channel.coefficients().column(orbital);
                for (int row = 0; row < size; row++)
                {
                    for (int other = 0; other < size; other++)
                    {
                        spin.set(row, other, spin.get(row, other) + weight * column[row] * column[other]);
                    }
                }
            }
        }
        return spin;
    }

    /** Returns the set of orbitals for the spin, or {@code null} if there is none. */
    public Channel channel(String spin)
    {
        return channels.stream().filter(channel -> channel.spin().equals(spin)).findFirst().orElse(null);
    }

    /** Returns an occupancy array with {@code count} orbitals from {@code from} holding one electron each. */
    private static int[] filled(int size, int from, int count)
    {
        int[] occupancy = new int[size];
        for (int index = from; index < from + count; index++)
        {
            occupancy[index] = 1;
        }
        return occupancy;
    }
}
