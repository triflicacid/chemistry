package com.ruben.chemistry.query;

import com.ruben.chemistry.core.Molecule;

/** A predicate against a whole {@link Molecule}. */
@FunctionalInterface
public interface MoleculeQuery
{
    boolean matches(Molecule molecule);

    /** Matches molecules satisfying both queries. */
    default MoleculeQuery and(MoleculeQuery other)
    {
        return molecule -> matches(molecule) && other.matches(molecule);
    }

    /** Matches molecules satisfying either query. */
    default MoleculeQuery or(MoleculeQuery other)
    {
        return molecule -> matches(molecule) || other.matches(molecule);
    }

    /** Matches molecules satisfying exactly one of the two queries. */
    default MoleculeQuery exclusiveOr(MoleculeQuery other)
    {
        return molecule -> matches(molecule) ^ other.matches(molecule);
    }

    /** Matches molecules not satisfying this query. */
    default MoleculeQuery negate()
    {
        return molecule -> !matches(molecule);
    }
}
