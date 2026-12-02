package com.ruben.chemistry.validate;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;

import java.util.List;

/**
 * One thing a {@link Check} found in a molecule.
 *
 * @param message the finding in words, naming the atoms and counts it is about
 * @param atoms the atoms it is about, by reference identity, unmodifiable and possibly empty
 * @param bonds the bonds it is about, by reference identity, unmodifiable and possibly empty
 */
public record Finding(Rule rule, String message, List<Atom> atoms, List<Bond> bonds)
{
    public Finding
    {
        atoms = List.copyOf(atoms);
        bonds = List.copyOf(bonds);
    }

    /** Creates a finding about one atom. */
    public static Finding atAtom(Rule rule, Atom atom, String message)
    {
        return new Finding(rule, message, List.of(atom), List.of());
    }

    /** Creates a finding about one bond and its two atoms. */
    public static Finding atBond(Rule rule, Bond bond, String message)
    {
        return new Finding(rule, message, List.of(bond.first(), bond.second()), List.of(bond));
    }

    /** Creates a finding about the molecule rather than any part of it. */
    public static Finding atMolecule(Rule rule, String message)
    {
        return new Finding(rule, message, List.of(), List.of());
    }

    public Severity severity()
    {
        return rule.severity();
    }

    public Category category()
    {
        return rule.category();
    }
}
