package com.ruben.chemistry.formula;

import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.query.MoleculeQuery;

/**
 * A unit written either side of a {@code .} in a fragmented formula, such as the {@code 5H2O} of {@code CuSO4.5H2O}.
 *
 * @param count how many of the unit there are, at least one
 */
public record FormulaUnit(Molecule structure, int count)
{
    public FormulaUnit
    {
        if (count < 1)
        {
            throw new IllegalArgumentException("a unit stands for at least one fragment: " + count);
        }
    }

    /** Returns the formula of one of this unit, counting a combined unit's fragments together. */
    public MolecularFormula formula()
    {
        return MolecularFormula.of(structure);
    }

    /** Returns whether the unit's structure carries a net formal charge. */
    public boolean isCharged()
    {
        return formula().charge() != 0;
    }

    /** Returns whether the query matches some substructure of the unit. */
    public boolean matches(MoleculeQuery query)
    {
        return query.matches(structure);
    }

    /** Writes the unit, prefixed by its count where there is more than one, e.g. {@code 5H2O}. */
    public String render(FormulaSettings settings)
    {
        return (count > 1 ? String.valueOf(count) : "") + settings.write(structure);
    }

    @Override
    public String toString()
    {
        return render(FormulaSettings.molecular());
    }
}
