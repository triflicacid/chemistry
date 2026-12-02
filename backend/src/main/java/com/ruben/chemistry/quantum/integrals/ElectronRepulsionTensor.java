package com.ruben.chemistry.quantum.integrals;

/**
 * Every electron-repulsion integral {@code (ij|kl)} over a basis, between the density {@code i(1) j(1)} and {@code k(2) l(2)}.
 * <p>
 * The integral is unchanged by swapping {@code i} and {@code j}, {@code k} and {@code l}, or the two densities, so one of each eight is kept.
 */
public final class ElectronRepulsionTensor
{
    private final int size;
    private final double[] values;

    ElectronRepulsionTensor(int size, double[] values)
    {
        this.size = size;
        this.values = values;
    }

    /**
     * Returns how many values a tensor over {@code size} functions keeps.
     *
     * @throws IllegalArgumentException if there are too many to hold
     */
    static int length(int size)
    {
        long pairs = (long) size * (size + 1) / 2;
        long length = pairs * (pairs + 1) / 2;
        if (length > Integer.MAX_VALUE)
        {
            throw new IllegalArgumentException(size + " basis functions have too many electron-repulsion integrals to hold");
        }
        return (int) length;
    }

    /**
     * Returns where the integral between two density pairs is kept.
     *
     * @param first the pair index of the first density, where pair {@code (i, j)} with {@code i >= j} is {@code i (i + 1) / 2 + j}
     * @param second the pair index of the second density, no greater than {@code first}
     */
    static int slot(int first, int second)
    {
        return first * (first + 1) / 2 + second;
    }

    public int size()
    {
        return size;
    }

    /** Returns the repulsion {@code (ij|kl)} in hartree. */
    public double get(int i, int j, int k, int l)
    {
        int first = i >= j ? i * (i + 1) / 2 + j : j * (j + 1) / 2 + i;
        int second = k >= l ? k * (k + 1) / 2 + l : l * (l + 1) / 2 + k;
        return values[first >= second ? slot(first, second) : slot(second, first)];
    }
}
