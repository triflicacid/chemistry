package com.ruben.chemistry.quantum.integrals;

/**
 * The Hermite Coulomb integrals {@code R_tuv}.
 * <p>
 * For a Gaussian pair with total exponent {@code p} and separation {@code (X, Y, Z)} from the pair's centre to the other point,
 * {@code R_tuv} is {@code F_0(p (X^2 + Y^2 + Z^2))} differentiated {@code t}, {@code u} and {@code v} times with respect to
 * {@code X}, {@code Y} and {@code Z}, where {@code F_0} is the Boys function.
 */
public final class HermiteCoulomb
{
    private HermiteCoulomb()
    {
    }

    /**
     * Returns {@code r[t][u][v]} holding {@code R_tuv} for every {@code t + u + v <= maxOrder}, each dimension of length {@code maxOrder + 1}.
     *
     * @param maxOrder at least 0
     * @param exponent the total exponent {@code p}, must be positive
     * @param x separation in bohr
     * @param y separation in bohr
     * @param z separation in bohr
     * @throws IllegalArgumentException if {@code maxOrder} is negative or {@code exponent} is not positive
     */
    public static double[][][] integrals(int maxOrder, double exponent, double x, double y, double z)
    {
        double[] flat = flat(maxOrder, exponent, x, y, z);
        int size = maxOrder + 1;
        double[][][] r = new double[size][size][size];
        for (int t = 0; t < size; t++)
        {
            for (int u = 0; u < size; u++)
            {
                for (int v = 0; v < size; v++)
                {
                    r[t][u][v] = flat[(t * size + u) * size + v];
                }
            }
        }
        return r;
    }

    /**
     * The same integrals as {@link #integrals} in one cheaper array.
     *
     * @param maxOrder at least 0
     * @param exponent the total exponent {@code p}, must be positive
     * @param x separation in bohr
     * @param y separation in bohr
     * @param z separation in bohr
     * @return {@code R_tuv} at {@code (t * size + u) * size + v} in the first {@code size^3} entries, {@code size = maxOrder + 1},
     *     the rest being workspace
     * @throws IllegalArgumentException if {@code maxOrder} is negative or {@code exponent} is not positive
     */
    static double[] flat(int maxOrder, double exponent, double x, double y, double z)
    {
        if (maxOrder < 0)
        {
            throw new IllegalArgumentException("order must not be negative, was " + maxOrder);
        }
        if (!(exponent > 0.0))
        {
            throw new IllegalArgumentException("exponent must be positive, was " + exponent);
        }
        int size = maxOrder + 1;
        int cube = size * size * size;
        double[] boys = BoysFunction.values(maxOrder, exponent * (x * x + y * y + z * z));

        // r holds R^n_tuv at n * cube + (t * size + u) * size + v, lowered to n = 0 one order at a time from (-2p)^n F_n at order zero
        double[] r = new double[size * cube];
        double factor = 1.0;
        for (int n = 0; n < size; n++)
        {
            r[n * cube] = factor * boys[n];
            factor *= -2.0 * exponent;
        }

        for (int order = 1; order <= maxOrder; order++)
        {
            for (int n = 0; n <= maxOrder - order; n++)
            {
                int lower = (n + 1) * cube;
                for (int t = 0; t <= order; t++)
                {
                    for (int u = 0; u <= order - t; u++)
                    {
                        int v = order - t - u;
                        r[n * cube + (t * size + u) * size + v] = raise(r, lower, size, t, u, v, x, y, z);
                    }
                }
            }
        }
        return r;
    }

    /** Returns {@code R^n_tuv} from the entries one order lower at {@code n + 1}, which start at {@code lower} in {@code r}. */
    private static double raise(double[] r, int lower, int size, int t, int u, int v, double x, double y, double z)
    {
        // each step lowers one index by one and, for indices of 2 or more, also by two
        if (t > 0)
        {
            return (t > 1 ? (t - 1) * r[lower + ((t - 2) * size + u) * size + v] : 0.0) + x * r[lower + ((t - 1) * size + u) * size + v];
        }
        if (u > 0)
        {
            return (u > 1 ? (u - 1) * r[lower + (t * size + u - 2) * size + v] : 0.0) + y * r[lower + (t * size + u - 1) * size + v];
        }
        return (v > 1 ? (v - 1) * r[lower + (t * size + u) * size + v - 2] : 0.0) + z * r[lower + (t * size + u) * size + v - 1];
    }
}
