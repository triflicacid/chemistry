package com.ruben.chemistry.canonical;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.core.Stereochemistry;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Everything about one atom that does not depend on the atoms around it.
 *
 * @param isotope mass number, or {@code -1} when none is declared
 * @param hydrogenCount hydrogens carried in total, implicit ones included
 * @param hydrogenIsotopes stable text for the isotopically labelled hydrogens, empty when none
 * @param ringCount relevant cycles the atom lies in
 * @param smallestRing size of the smallest cycle the atom lies in, or zero when in none
 * @param stereoRole parts played in the declared stereochemistry, as {@link Stereochemistry#roleOf} encodes it
 */
public record AtomInvariant(
    String element,
    boolean aromatic,
    int charge,
    int isotope,
    int hydrogenCount,
    String hydrogenIsotopes,
    int degree,
    int ringCount,
    int smallestRing,
    int stereoRole) implements Comparable<AtomInvariant>
{
    /** The total order invariants, and so the atoms carrying them, are placed in. */
    private static final Comparator<AtomInvariant> ORDER = Comparator
        .comparing(AtomInvariant::element)
        .thenComparing(AtomInvariant::aromatic)
        .thenComparingInt(AtomInvariant::charge)
        .thenComparingInt(AtomInvariant::isotope)
        .thenComparingInt(AtomInvariant::hydrogenCount)
        .thenComparing(AtomInvariant::hydrogenIsotopes)
        .thenComparingInt(AtomInvariant::degree)
        .thenComparingInt(AtomInvariant::ringCount)
        .thenComparingInt(AtomInvariant::smallestRing)
        .thenComparingInt(AtomInvariant::stereoRole);

    /**
     * Describes an atom's own properties.
     *
     * @param stereoRole as in the record, or zero when stereochemistry is ignored
     */
    public static AtomInvariant of(Molecule molecule, Atom atom, int stereoRole)
    {
        List<Bond> bonds = molecule.bondsOf(atom);
        int smallestRing = molecule.ringSizes(atom).stream().mapToInt(Integer::intValue).min().orElse(0);
        return new AtomInvariant(
            atom.element(),
            atom.aromatic(),
            atom.charge(),
            atom.isotope().orElse(-1),
            molecule.totalHydrogenCount(atom),
            renderHydrogenIsotopes(atom),
            bonds.size(),
            molecule.ringCount(atom),
            smallestRing,
            stereoRole);
    }

    /** Returns the atom's hydrogen labels as text ascending by mass number, e.g. {@code "2:1"}. */
    private static String renderHydrogenIsotopes(Atom atom)
    {
        if (atom.hydrogenIsotopes().isEmpty())
        {
            return "";
        }
        return atom.hydrogenIsotopes().entrySet().stream()
            .map(entry -> entry.getKey() + ":" + entry.getValue())
            .collect(Collectors.joining(","));
    }

    @Override
    public int compareTo(AtomInvariant other)
    {
        return ORDER.compare(this, other);
    }
}
