package com.ruben.chemistry.query;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.Elements;
import com.ruben.chemistry.core.Molecule;

import java.util.Set;

/** Factory methods for common {@link AtomPredicate}s. */
public final class AtomPredicates
{
    private AtomPredicates()
    {
    }

    /** Matches any atom. */
    public static AtomPredicate any()
    {
        return (molecule, atom) -> true;
    }

    /** Matches atoms of the element with this symbol. */
    public static AtomPredicate element(String element)
    {
        return (molecule, atom) -> atom.element().equals(element);
    }

    /**
     * Matches atoms of the element with this atomic number.
     *
     * @throws IllegalArgumentException if {@code atomicNumber} has no known element
     */
    public static AtomPredicate atomicNumber(int atomicNumber)
    {
        return element(Elements.symbolOf(atomicNumber));
    }

    /** Matches aromatic atoms of the element with this symbol. */
    public static AtomPredicate aromatic(String element)
    {
        return element(element).and((molecule, atom) -> atom.aromatic());
    }

    public static AtomPredicate charge(int charge)
    {
        return (molecule, atom) -> atom.charge() == charge;
    }

    public static AtomPredicate isotope(int isotope)
    {
        return (molecule, atom) -> atom.isotope().isPresent() && atom.isotope().getAsInt() == isotope;
    }

    public static AtomPredicate atomClass(int atomClass)
    {
        return (molecule, atom) -> atom.atomClass().isPresent() && atom.atomClass().getAsInt() == atomClass;
    }

    /** Matches atoms with at least one ring bond. */
    public static AtomPredicate inRing()
    {
        return AtomPredicates::isInRing;
    }

    /** Matches atoms with no ring bond. */
    public static AtomPredicate notInRing()
    {
        return (molecule, atom) -> !isInRing(molecule, atom);
    }

    private static boolean isInRing(Molecule molecule, Atom atom)
    {
        Set<Bond> ringBonds = molecule.ringBonds();
        return molecule.bondsOf(atom).stream().anyMatch(ringBonds::contains);
    }

    /** Matches atoms belonging to exactly this many of {@link Molecule#rings()}. */
    public static AtomPredicate ringCount(int count)
    {
        return (molecule, atom) -> molecule.ringCount(atom) == count;
    }

    /** Matches atoms belonging to a ring of this size. */
    public static AtomPredicate ringSize(int size)
    {
        return (molecule, atom) -> molecule.ringSizes(atom).contains(size);
    }

    /** Matches atoms with this many explicit bonds (the SMARTS {@code D} primitive). */
    public static AtomPredicate degree(int count)
    {
        return (molecule, atom) -> molecule.bondsOf(atom).size() == count;
    }

    /** Matches atoms with this many hydrogens, explicit or inferred. */
    public static AtomPredicate hydrogenCount(int count)
    {
        return (molecule, atom) -> molecule.totalHydrogenCount(atom) == count;
    }

    public static AtomPredicate implicitHydrogenCount(int count)
    {
        return (molecule, atom) -> molecule.implicitHydrogenCount(atom) == count;
    }

    public static AtomPredicate valence(int count)
    {
        return (molecule, atom) -> molecule.valence(atom) == count;
    }

    /** Matches atoms with this many connections, counting bonds plus hydrogens. */
    public static AtomPredicate connectivity(int count)
    {
        return (molecule, atom) -> molecule.bondsOf(atom).size() + molecule.totalHydrogenCount(atom) == count;
    }

    /**
     * Matches atoms that {@code subPattern} matches with its first atom position bound to them.
     *
     * @throws IllegalArgumentException if {@code subPattern} has no atoms
     */
    public static AtomPredicate recursive(Query subPattern)
    {
        QueryAtom anchorPosition = subPattern.anchorAtom()
            .orElseThrow(() -> new IllegalArgumentException("Recursive sub-pattern must have at least one atom"));
        return (molecule, atom) -> new SubstructureMatcher(molecule).matches(subPattern, anchorPosition, atom);
    }

    /** Matches atoms equal to {@code template} in element, aromaticity, charge and any isotope or hydrogen count it sets. */
    public static AtomPredicate exactly(Atom template)
    {
        return (molecule, atom) ->
            atom.element().equals(template.element())
                && atom.aromatic() == template.aromatic()
                && atom.charge() == template.charge()
                && (template.isotope().isEmpty() || atom.isotope().equals(template.isotope()))
                && (template.hydrogenCount().isEmpty() || atom.hydrogenCount().equals(template.hydrogenCount()));
    }
}
