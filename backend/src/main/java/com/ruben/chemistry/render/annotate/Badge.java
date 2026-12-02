package com.ruben.chemistry.render.annotate;

import com.ruben.chemistry.render.Colour;

import java.util.Objects;
import java.util.Optional;

/** A short piece of text attached to an atom or bond, in the annotation style's colour if none is given. */
public record Badge(String text, Optional<Colour> colour)
{
    public static Badge of(String text)
    {
        return new Badge(text, Optional.empty());
    }

    public static Badge of(String text, Colour colour)
    {
        return new Badge(text, Optional.of(colour));
    }
}
