package com.ruben.chemistry.quantum.integrals;

import com.ruben.chemistry.quantum.basis.ContractedGaussian;
import com.ruben.chemistry.quantum.linalg.Matrix;

import java.util.List;

/** Integrals over pairs of Cartesian Gaussian basis functions, in bohr and hartree. */
public final class OneElectronIntegrals
{
    private OneElectronIntegrals()
    {
    }

    @FunctionalInterface
    private interface PrimitiveIntegral
    {
        /** Returns the integral between primitive {@code i} of {@code a} and primitive {@code j} of {@code b}, both unnormalised. */
        double evaluate(ContractedGaussian a, int i, ContractedGaussian b, int j);
    }

    /** Returns the integral over all space of the product of the two functions. */
    public static double overlap(ContractedGaussian a, ContractedGaussian b)
    {
        return contract(OneElectronIntegrals::overlapPrimitive, a, b);
    }

    /** Returns the symmetric overlap matrix over the basis. */
    public static Matrix overlapMatrix(List<ContractedGaussian> basis)
    {
        return matrix(OneElectronIntegrals::overlapPrimitive, basis);
    }

    /** Returns the integral of {@code a} times {@code -1/2 nabla^2} of {@code b}. */
    public static double kinetic(ContractedGaussian a, ContractedGaussian b)
    {
        return contract(OneElectronIntegrals::kineticPrimitive, a, b);
    }

    /** Returns the symmetric kinetic-energy matrix over the basis. */
    public static Matrix kineticMatrix(List<ContractedGaussian> basis)
    {
        return matrix(OneElectronIntegrals::kineticPrimitive, basis);
    }

    /** Returns the integral of {@code a b} times the Coulomb attraction to the nuclei, negative for positive charges. */
    public static double nuclearAttraction(ContractedGaussian a, ContractedGaussian b, List<PointCharge> nuclei)
    {
        return contract((first, i, second, j) -> nuclearAttractionPrimitive(first, i, second, j, nuclei), a, b);
    }

    /** Returns the symmetric nuclear-attraction matrix over the basis. */
    public static Matrix nuclearAttractionMatrix(List<ContractedGaussian> basis, List<PointCharge> nuclei)
    {
        return matrix((first, i, second, j) -> nuclearAttractionPrimitive(first, i, second, j, nuclei), basis);
    }

    /** Returns the one-electron Hamiltonian, the kinetic-energy matrix plus the nuclear-attraction matrix. */
    public static Matrix coreHamiltonian(List<ContractedGaussian> basis, List<PointCharge> nuclei)
    {
        return kineticMatrix(basis).plus(nuclearAttractionMatrix(basis, nuclei));
    }

    private static double contract(PrimitiveIntegral integral, ContractedGaussian a, ContractedGaussian b)
    {
        double sum = 0.0;
        for (int i = 0; i < a.size(); i++)
        {
            for (int j = 0; j < b.size(); j++)
            {
                sum += a.coefficient(i) * b.coefficient(j) * integral.evaluate(a, i, b, j);
            }
        }
        return sum;
    }

    private static Matrix matrix(PrimitiveIntegral integral, List<ContractedGaussian> basis)
    {
        int n = basis.size();
        Matrix result = new Matrix(n, n);
        for (int row = 0; row < n; row++)
        {
            // the operators are symmetric, so only the upper triangle is computed
            for (int column = row; column < n; column++)
            {
                double value = contract(integral, basis.get(row), basis.get(column));
                result.set(row, column, value);
                result.set(column, row, value);
            }
        }
        return result;
    }

    /** Returns the overlap of two unnormalised primitives, one from each function. */
    private static double overlapPrimitive(ContractedGaussian a, int i, ContractedGaussian b, int j)
    {
        double[] overlap = overlapsByAxis(a, i, b, j);
        return overlap[0] * overlap[1] * overlap[2];
    }

    /** Returns the kinetic-energy integral between two unnormalised primitives, one from each function. */
    private static double kineticPrimitive(ContractedGaussian a, int i, ContractedGaussian b, int j)
    {
        double exponentA = a.exponent(i);
        double exponentB = b.exponent(j);
        int[] powersA = powers(a);
        int[] powersB = powers(b);
        double[] separation = separation(a, b);
        double[] overlap = overlapsByAxis(a, i, b, j);

        double[] kinetic = new double[3];
        for (int axis = 0; axis < 3; axis++)
        {
            kinetic[axis] = kinetic1d(powersA[axis], powersB[axis], separation[axis], exponentA, exponentB);
        }

        // the operator is a sum over axes, and each term only changes the factor on its own axis
        return kinetic[0] * overlap[1] * overlap[2] + overlap[0] * kinetic[1] * overlap[2] + overlap[0] * overlap[1] * kinetic[2];
    }

    /** Returns the attraction to every nucleus between two unnormalised primitives, one from each function. */
    private static double nuclearAttractionPrimitive(ContractedGaussian a, int i, ContractedGaussian b, int j, List<PointCharge> nuclei)
    {
        HermitePair pair = HermitePair.of(a, i, b, j);
        double p = pair.exponent();
        double[] centre = pair.centre();
        double[][] expansion = pair.expansion();

        double sum = 0.0;
        for (PointCharge nucleus : nuclei)
        {
            double[][][] coulomb = HermiteCoulomb.integrals(pair.order(), p, centre[0] - nucleus.position().x(), centre[1] - nucleus.position().y(), centre[2] - nucleus.position().z());
            double attraction = 0.0;
            for (int t = 0; t < expansion[0].length; t++)
            {
                for (int u = 0; u < expansion[1].length; u++)
                {
                    for (int v = 0; v < expansion[2].length; v++)
                    {
                        attraction += expansion[0][t] * expansion[1][u] * expansion[2][v] * coulomb[t][u][v];
                    }
                }
            }
            // an electron is attracted to a positive charge, so each nucleus lowers the energy
            sum -= nucleus.charge() * attraction;
        }
        return 2.0 * Math.PI / p * sum;
    }

    /** Returns the one-dimensional integral of {@code -1/2 d^2/dx^2} between two Cartesian Gaussians. */
    private static double kinetic1d(int i, int j, double separation, double a, double b)
    {
        // d^2/dx^2 of (x - B)^j exp(-b (x - B)^2) is j(j-1) power j-2, minus 2b(2j+1) power j, plus 4b^2 power j+2, so only shifted-power overlaps are needed
        double lower = j >= 2 ? j * (j - 1) * overlap1d(i, j - 2, separation, a, b) : 0.0;
        double same = -2.0 * b * (2 * j + 1) * overlap1d(i, j, separation, a, b);
        double upper = 4.0 * b * b * overlap1d(i, j + 2, separation, a, b);
        return -0.5 * (lower + same + upper);
    }

    /** Returns the one-dimensional overlap of two unnormalised Cartesian Gaussians. */
    private static double overlap1d(int i, int j, double separation, double a, double b)
    {
        return HermiteExpansion.coefficient(i, j, 0, separation, a, b) * Math.sqrt(Math.PI / (a + b));
    }

    /** Returns the one-dimensional overlaps on x, y and z between one primitive of each function. */
    private static double[] overlapsByAxis(ContractedGaussian a, int i, ContractedGaussian b, int j)
    {
        int[] powersA = powers(a);
        int[] powersB = powers(b);
        double[] separation = separation(a, b);
        double[] overlap = new double[3];
        for (int axis = 0; axis < 3; axis++)
        {
            overlap[axis] = overlap1d(powersA[axis], powersB[axis], separation[axis], a.exponent(i), b.exponent(j));
        }
        return overlap;
    }

    private static int[] powers(ContractedGaussian function)
    {
        return new int[] {function.angular().lx(), function.angular().ly(), function.angular().lz()};
    }

    private static double[] separation(ContractedGaussian a, ContractedGaussian b)
    {
        return new double[] {a.centre().x() - b.centre().x(), a.centre().y() - b.centre().y(), a.centre().z() - b.centre().z()};
    }
}
