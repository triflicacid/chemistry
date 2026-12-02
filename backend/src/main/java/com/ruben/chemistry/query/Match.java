package com.ruben.chemistry.query;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.util.IdentitySet;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** One way a {@link Query} matched a substructure of a molecule. */
public final class Match
{
    private final Map<QueryAtom, Atom> atomOf;
    private final Molecule molecule;

    Match(Map<QueryAtom, Atom> atomOf, Molecule molecule)
    {
        this.atomOf = atomOf;
        this.molecule = molecule;
    }

    /** The real atom mapped to a query position (by reference), or empty if it isn't in this match. */
    public Optional<Atom> atomOf(QueryAtom queryAtom)
    {
        return Optional.ofNullable(atomOf.get(queryAtom));
    }

    /** The real atoms this match covers. */
    public Set<Atom> atoms()
    {
        return IdentitySet.copyOf(atomOf.values());
    }

    /**
     * Merges this match with another against the same molecule.
     *
     * @throws IllegalArgumentException if {@code other} is against a different molecule
     */
    Match combinedWith(Match other)
    {
        if (molecule != other.molecule)
        {
            throw new IllegalArgumentException("Cannot combine matches against different molecules");
        }
        if (other.atomOf.isEmpty())
        {
            return this;
        }

        Map<QueryAtom, Atom> merged = new IdentityHashMap<>(atomOf);
        merged.putAll(other.atomOf);
        return new Match(merged, molecule);
    }

    /** The sub-molecule induced by this match's atoms and the bonds between them. */
    public Molecule substructure()
    {
        Set<Atom> atoms = atoms();

        Molecule.Builder builder = new Molecule.Builder();
        atoms.forEach(builder::addAtom);
        molecule.bonds().stream()
            .filter(bond -> atoms.contains(bond.first()) && atoms.contains(bond.second()))
            .forEach(builder::addBond);
        return builder.build();
    }
}
