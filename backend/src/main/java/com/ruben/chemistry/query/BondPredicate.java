package com.ruben.chemistry.query;

import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.Molecule;

/** A SMARTS bond primitive, tested in the context of its molecule. */
@FunctionalInterface
public interface BondPredicate
{
    boolean matches(Molecule molecule, Bond bond);

    /** Matches bonds satisfying both this predicate and {@code other}. */
    default BondPredicate and(BondPredicate other)
    {
        return (molecule, bond) -> matches(molecule, bond) && other.matches(molecule, bond);
    }

    /** Matches bonds satisfying either this predicate or {@code other}. */
    default BondPredicate or(BondPredicate other)
    {
        return (molecule, bond) -> matches(molecule, bond) || other.matches(molecule, bond);
    }

    /** Matches bonds not satisfying this predicate. */
    default BondPredicate negate()
    {
        return (molecule, bond) -> !matches(molecule, bond);
    }
}
