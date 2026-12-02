package com.ruben.chemistry.render;

import com.ruben.chemistry.core.Molecule;

import java.util.Objects;
import java.util.OptionalInt;

/**
 * One atom of a {@link Depiction}.
 *
 * @param placementIndex index within the depiction's atoms
 * @param element canonical element symbol, {@code "*"} for a wildcard atom
 * @param isotope mass number to label, or empty for none
 * @param hydrogens hydrogens gathered into the atom's label
 * @param vertex whether the atom is a bare corner rather than written out
 * @param sourceAtom index of the {@link Molecule#atoms() molecule atom}, or empty for a hydrogen the depiction made up
 * @param fragment index of the disconnected part, counted from 0 by first atom
 * @param position position in depiction space
 */
public record AtomPlacement(
    int placementIndex,
    String element,
    OptionalInt isotope,
    int charge,
    int hydrogens,
    boolean aromatic,
    boolean vertex,
    OptionalInt sourceAtom,
    int fragment,
    Point position)
{
    public AtomPlacement
    {
        Objects.requireNonNull(element, "element");
        Objects.requireNonNull(isotope, "isotope");
        Objects.requireNonNull(sourceAtom, "sourceAtom");
        Objects.requireNonNull(position, "position");
        if (placementIndex < 0)
        {
            throw new IllegalArgumentException("Atom placement index cannot be negative, but was " + placementIndex);
        }
        if (hydrogens < 0)
        {
            throw new IllegalArgumentException("An atom cannot carry " + hydrogens + " hydrogens");
        }
    }

    /** An atom with no hydrogens in its own label. */
    public static AtomPlacement of(
        int placementIndex,
        String element,
        OptionalInt isotope,
        int charge,
        boolean aromatic,
        OptionalInt sourceAtom,
        Point position)
    {
        return new AtomPlacement(placementIndex, element, isotope, charge, 0, aromatic, false, sourceAtom, 0, position);
    }

    /** Whether this atom is an implicit hydrogen the depiction made explicit. */
    public boolean isGeneratedHydrogen()
    {
        return sourceAtom.isEmpty();
    }

    /** This placement drawn as a vertex or not. */
    public AtomPlacement asVertex(boolean vertex)
    {
        return new AtomPlacement(placementIndex, element, isotope, charge, hydrogens, aromatic, vertex, sourceAtom, fragment, position);
    }

    /** This placement in another fragment. */
    public AtomPlacement inFragment(int fragment)
    {
        return new AtomPlacement(placementIndex, element, isotope, charge, hydrogens, aromatic, vertex, sourceAtom, fragment, position);
    }

    /** This placement renumbered. */
    public AtomPlacement withIndex(int placementIndex)
    {
        return new AtomPlacement(placementIndex, element, isotope, charge, hydrogens, aromatic, vertex, sourceAtom, fragment, position);
    }

    /** This placement moved. */
    public AtomPlacement at(Point position)
    {
        return new AtomPlacement(placementIndex, element, isotope, charge, hydrogens, aromatic, vertex, sourceAtom, fragment, position);
    }
}
