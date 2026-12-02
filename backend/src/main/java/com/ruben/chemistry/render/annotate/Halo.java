package com.ruben.chemistry.render.annotate;

import com.ruben.chemistry.render.Colour;

/**
 * A soft highlight drawn behind an atom or bond.
 *
 * @param radiusScale the size relative to the default
 */
public record Halo(Colour colour, double radiusScale)
{
    public static Halo of(Colour colour)
    {
        return new Halo(colour, 1);
    }
}
