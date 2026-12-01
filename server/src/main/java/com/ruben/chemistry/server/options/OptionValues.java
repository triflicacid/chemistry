package com.ruben.chemistry.server.options;

import com.ruben.chemistry.server.molecule.MoleculeException;

import java.util.List;

/** Validates client-supplied option values. */
public final class OptionValues
{
    private OptionValues()
    {
    }

    /** @param value {@code null} for the default, which is allowed */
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

    /** @throws MoleculeException {@code INVALID_OPTIONS} if {@code value} is outside {@code [min, max]} */
    public static double number(String name, double value, double min, double max)
    {
        if (value < min || value > max)
        {
            throw invalid(name, "must be between " + min + " and " + max);
        }
        return value;
    }

    public static MoleculeException invalid(String name, String problem)
    {
        return new MoleculeException("INVALID_OPTIONS", "options." + name + ": " + problem);
    }
}
