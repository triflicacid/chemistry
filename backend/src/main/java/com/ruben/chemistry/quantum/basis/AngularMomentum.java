package com.ruben.chemistry.quantum.basis;

import java.util.ArrayList;
import java.util.List;

/**
 * The angular shape {@code x^lx y^ly z^lz exp(-a r^2)} of a Cartesian Gaussian, where {@code lx + ly + lz} is the shell (0 is s, 1 p, 2 d).
 */
public record AngularMomentum(int lx, int ly, int lz)
{
    public AngularMomentum
    {
        if (lx < 0 || ly < 0 || lz < 0)
        {
            throw new IllegalArgumentException("powers must not be negative: " + lx + ", " + ly + ", " + lz);
        }
    }

    /** Returns the total angular momentum, {@code lx + ly + lz}. */
    public int total()
    {
        return lx + ly + lz;
    }

    /**
     * Returns every Cartesian component of shell {@code l}, x varying slowest (p is x, y, z; d is xx, xy, xz, yy, yz, zz).
     *
     * @throws IllegalArgumentException if {@code l} is negative
     */
    public static List<AngularMomentum> shell(int l)
    {
        if (l < 0)
        {
            throw new IllegalArgumentException("angular momentum must not be negative, was " + l);
        }
        List<AngularMomentum> components = new ArrayList<>();
        for (int lx = l; lx >= 0; lx--)
        {
            for (int ly = l - lx; ly >= 0; ly--)
            {
                components.add(new AngularMomentum(lx, ly, l - lx - ly));
            }
        }
        return List.copyOf(components);
    }
}
