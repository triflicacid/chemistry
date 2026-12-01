package com.ruben.chemistry.server.options;

import com.ruben.chemistry.server.molecule.MoleculeException;

import java.util.List;

/** Validates client-supplied option values. */
public final class OptionValues
{
    private OptionValues()
    {
    }

    /**
     * Returns {@code value} if it is one of the choices.
     *
     * @param value {@code null} for the default
     * @throws MoleculeException {@code INVALID_OPTIONS} if {@code value} is not allowed
     */
    public static String choice(String name, String value, List<OptionSchema.Choice> choices)
    {
        if (value == null)
        {
            return null;
        }

        List<String> allowed = choices.stream().map(OptionSchema.Choice::value).toList();
        if (!allowed.contains(value))
        {
            throw invalid(name, "must be one of " + allowed);
        }
        return value;
    }

    /**
     * Returns {@code value} if it lies in {@code [min, max]}.
     *
     * @throws MoleculeException {@code INVALID_OPTIONS} if {@code value} is out of range
     */
    public static double number(String name, double value, double min, double max)
    {
        if (value < min || value > max)
        {
            throw invalid(name, "must be between " + min + " and " + max);
        }
        return value;
    }

    /** An {@code INVALID_OPTIONS} exception naming the option and its problem. */
    public static MoleculeException invalid(String name, String problem)
    {
        return new MoleculeException("INVALID_OPTIONS", "options." + name + ": " + problem);
    }
}
