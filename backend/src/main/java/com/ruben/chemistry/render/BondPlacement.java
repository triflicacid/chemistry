package com.ruben.chemistry.render;

import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.core.Molecule;

import java.util.Objects;
import java.util.OptionalInt;

/**
 * One bond of a {@link Depiction}, drawn between two {@link AtomPlacement}s.
 *
 * @param first index of the atom the bond is drawn from, the stereocentre of a stereo bond
 * @param second index of the atom the bond is drawn to
 * @param style how the bond leaves the plane of the page
 * @param sourceBond index of the {@link Molecule#bonds() molecule bond}, or empty for a bond to a made-up hydrogen
 */
public record BondPlacement(int first, int second, BondOrder order, BondStyle style, OptionalInt sourceBond)
{
    public BondPlacement
    {
        if (first < 0 || second < 0)
        {
            throw new IllegalArgumentException("Bond placement indices cannot be negative, but were " + first + " and " + second);
        }
        if (first == second)
        {
            throw new IllegalArgumentException("A bond cannot join atom " + first + " to itself");
        }
    }

    public BondPlacement(int first, int second, BondOrder order, BondStyle style)
    {
        this(first, second, order, style, OptionalInt.empty());
    }

    /** This placement with another style. */
    public BondPlacement styled(BondStyle style)
    {
        return new BondPlacement(first, second, order, style, sourceBond);
    }

    /** This placement with its endpoints swapped. */
    public BondPlacement reversed()
    {
        return new BondPlacement(second, first, order, style, sourceBond);
    }
}
