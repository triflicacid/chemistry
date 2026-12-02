package com.ruben.chemistry.query;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Molecule;

/** A SMARTS atom primitive, tested in the context of its molecule. */
@FunctionalInterface
public interface AtomPredicate
{
    boolean matches(Molecule molecule, Atom atom);

    /** Matches atoms satisfying both this predicate and {@code other}. */
    default AtomPredicate and(AtomPredicate other)
    {
        return (molecule, atom) -> matches(molecule, atom) && other.matches(molecule, atom);
    }

    /** Matches atoms satisfying either this predicate or {@code other}. */
    default AtomPredicate or(AtomPredicate other)
    {
        return (molecule, atom) -> matches(molecule, atom) || other.matches(molecule, atom);
    }

    /** Matches atoms not satisfying this predicate. */
    default AtomPredicate negate()
    {
        return (molecule, atom) -> !matches(molecule, atom);
    }
}
