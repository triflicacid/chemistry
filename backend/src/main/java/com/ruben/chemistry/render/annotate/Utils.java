package com.ruben.chemistry.render.annotate;

import java.util.OptionalDouble;

/** Helpers shared by {@link AtomLook} and {@link BondLook}. */
final class Utils
{
    private Utils()
    {
    }

    /**
     * Checks a fraction, if present, is from 0 to 1.
     *
     * @param name what the fraction is, for the error message
     * @throws IllegalArgumentException if it falls outside that range
     */
    static void requireFraction(OptionalDouble value, String name)
    {
        if (value.isPresent() && !(value.getAsDouble() >= 0 && value.getAsDouble() <= 1))
        {
            throw new IllegalArgumentException("A look's " + name + " must be between 0 and 1, but was " + value.getAsDouble());
        }
    }

    static OptionalDouble firstPresent(OptionalDouble preferred, OptionalDouble fallback)
    {
        return preferred.isPresent() ? preferred : fallback;
    }
}
