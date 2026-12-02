package com.ruben.chemistry.quantum.integrals;

import com.ruben.chemistry.quantum.basis.ContractedGaussian;

/**
 * The product of one unnormalised Cartesian primitive from each of two basis functions, as a sum of Hermite Gaussians.
 *
 * @param exponent the total exponent {@code p}, the sum of the two primitives' exponents
 * @param centre x, y and z of the Hermite Gaussians, in bohr
 * @param expansion per axis, the coefficients {@code E_t} for {@code t} from 0 to the sum of the two powers on that axis
 * @param order the sum of the two functions' angular momenta, the largest {@code t + u + v}
 */
record HermitePair(double exponent, double[] centre, double[][] expansion, int order)
{
    /** Returns the product over the axes of the largest coefficient magnitude, which says how much the pair can matter. */
    double magnitude()
    {
        double product = 1.0;
        for (double[] axis : expansion)
        {
            double top = 0.0;
            for (double coefficient : axis)
            {
                top = Math.max(top, Math.abs(coefficient));
            }
            product *= top;
        }
        return product;
    }

    /** Returns the Hermite expansion of the product of primitive {@code i} of {@code a} and primitive {@code j} of {@code b}. */
    static HermitePair of(ContractedGaussian a, int i, ContractedGaussian b, int j)
    {
        double exponentA = a.exponent(i);
        double exponentB = b.exponent(j);
        double p = exponentA + exponentB;
        int[] powersA = {a.angular().lx(), a.angular().ly(), a.angular().lz()};
        int[] powersB = {b.angular().lx(), b.angular().ly(), b.angular().lz()};
        double[] centreA = {a.centre().x(), a.centre().y(), a.centre().z()};
        double[] centreB = {b.centre().x(), b.centre().y(), b.centre().z()};

        double[] centre = new double[3];
        double[][] expansion = new double[3][];
        int order = 0;
        for (int axis = 0; axis < 3; axis++)
        {
            // the product of two Gaussians is centred at the exponent-weighted mean of their centres
            centre[axis] = (exponentA * centreA[axis] + exponentB * centreB[axis]) / p;
            int top = powersA[axis] + powersB[axis];
            order += top;
            expansion[axis] = new double[top + 1];
            for (int t = 0; t <= top; t++)
            {
                expansion[axis][t] = HermiteExpansion.coefficient(powersA[axis], powersB[axis], t, centreA[axis] - centreB[axis], exponentA, exponentB);
            }
        }
        return new HermitePair(p, centre, expansion, order);
    }
}
