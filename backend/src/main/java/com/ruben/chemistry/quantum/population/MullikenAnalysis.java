package com.ruben.chemistry.quantum.population;

import com.ruben.chemistry.quantum.linalg.Matrix;
import com.ruben.chemistry.quantum.scf.ScfResult;
import com.ruben.chemistry.quantum.scf.SpinDensities;

import java.util.List;

/**
 * Mulliken population analysis, which splits each overlap density {@code P_mu_nu S_mu_nu} equally between the atoms of the two functions.
 */
public final class MullikenAnalysis
{
    private MullikenAnalysis()
    {
    }

    /**
     * Returns the electrons assigned to each atom, {@code N_A = sum over mu in A, nu of P_mu_nu S_mu_nu}.
     *
     * @param siteOfFunction the index of the atom each basis function is centred on, in basis order
     * @throws IllegalArgumentException if the site list does not match the basis or names an atom out of range
     */
    public static double[] populations(ScfResult result, List<Integer> siteOfFunction, int siteCount)
    {
        return populations(result.density(), result.overlap(), siteOfFunction, siteCount);
    }

    /**
     * Returns the electrons the density, of all electrons, one spin or their difference, assigns to each atom.
     *
     * @param siteOfFunction the index of the atom each basis function is centred on, in basis order
     * @throws IllegalArgumentException if the site list does not match the basis or names an atom out of range
     */
    public static double[] populations(Matrix density, Matrix overlap, List<Integer> siteOfFunction, int siteCount)
    {
        Matrix ps = density.times(overlap);
        if (siteOfFunction.size() != ps.rows())
        {
            throw new IllegalArgumentException("need a site for each of the " + ps.rows() + " basis functions, got " + siteOfFunction.size());
        }
        double[] populations = new double[siteCount];
        for (int mu = 0; mu < ps.rows(); mu++)
        {
            int site = siteOfFunction.get(mu);
            if (site < 0 || site >= siteCount)
            {
                throw new IllegalArgumentException("function " + mu + " is on site " + site + ", outside 0 to " + (siteCount - 1));
            }
            // the diagonal of P S is the electrons in mu, including half of each overlap it shares
            populations[site] += ps.get(mu, mu);
        }
        return populations;
    }

    /**
     * Returns the charge on each atom, its nuclear charge minus its electron population.
     *
     * @param siteOfFunction the index of the atom each basis function is centred on, in basis order
     * @param nuclearCharges the charge each atom's electrons see, in electrons, which is the effective charge when core electrons are replaced
     * @throws IllegalArgumentException if the site list does not match the basis or names an atom out of range
     */
    public static double[] charges(ScfResult result, List<Integer> siteOfFunction, double[] nuclearCharges)
    {
        double[] populations = populations(result, siteOfFunction, nuclearCharges.length);
        double[] charges = new double[populations.length];
        for (int site = 0; site < charges.length; site++)
        {
            charges[site] = nuclearCharges[site] - populations[site];
        }
        return charges;
    }

    /**
     * Returns the charge on each atom, its nuclear charge minus the population of both spins.
     *
     * @param siteOfFunction the index of the atom each basis function is centred on, in basis order
     * @param nuclearCharges the charge each atom's electrons see, in electrons, which is the effective charge when core electrons are replaced
     * @throws IllegalArgumentException if the site list does not match the basis or names an atom out of range
     */
    public static double[] charges(SpinDensities result, List<Integer> siteOfFunction, double[] nuclearCharges)
    {
        double[] populations = populations(result.totalDensity(), result.overlap(), siteOfFunction, nuclearCharges.length);
        double[] charges = new double[populations.length];
        for (int site = 0; site < charges.length; site++)
        {
            charges[site] = nuclearCharges[site] - populations[site];
        }
        return charges;
    }

    /**
     * Returns the unpaired electrons on each atom, the spin-up population less the spin-down population.
     *
     * @param siteOfFunction the index of the atom each basis function is centred on, in basis order
     * @throws IllegalArgumentException if the site list does not match the basis or names an atom out of range
     */
    public static double[] spinPopulations(SpinDensities result, List<Integer> siteOfFunction, int siteCount)
    {
        return populations(result.spinDensity(), result.overlap(), siteOfFunction, siteCount);
    }
}
