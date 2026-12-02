package com.ruben.chemistry.quantum.integrals;

/**
 * The McMurchie-Davidson Hermite expansion coefficients for products of one-dimensional Cartesian Gaussians.
 * <p>
 * They depend on the exponents, the powers and the distance between the centres.
 */
public final class HermiteExpansion
{
    private HermiteExpansion()
    {
    }

    /**
     * Returns the Hermite expansion coefficient {@code E_t^{ij}} from the McMurchie-Davidson recurrences.
     *
     * @param i power of the first Gaussian
     * @param j power of the second Gaussian
     * @param t Hermite order
     * @param separation distance between the centres, in bohr
     */
    public static double coefficient(int i, int j, int t, double separation, double a, double b)
    {
        if (t < 0 || t > i + j)
        {
            return 0.0;
        }
        double p = a + b;
        double q = a * b / p;
        if (i == 0 && j == 0)
        {
            return Math.exp(-q * separation * separation);
        }
        if (j == 0)
        {
            return coefficient(i - 1, j, t - 1, separation, a, b) / (2.0 * p)
                    - q * separation / a * coefficient(i - 1, j, t, separation, a, b)
                    + (t + 1) * coefficient(i - 1, j, t + 1, separation, a, b);
        }
        return coefficient(i, j - 1, t - 1, separation, a, b) / (2.0 * p)
                + q * separation / b * coefficient(i, j - 1, t, separation, a, b)
                + (t + 1) * coefficient(i, j - 1, t + 1, separation, a, b);
    }
}
