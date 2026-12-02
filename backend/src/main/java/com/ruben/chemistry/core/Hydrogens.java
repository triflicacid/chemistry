package com.ruben.chemistry.core;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.TreeMap;

/**
 * Moves a molecule's hydrogens between being counted on the atom they hang off and being atoms of their own.
 * <p>
 * This differs from {@link Molecule#implicitHydrogenCount(Atom)}, which asks whether a count was written or inferred.
 */
public final class Hydrogens
{
    private Hydrogens()
    {
    }

    /**
     * Rewrites a molecule so that every hydrogen it counted is an atom bonded to its owner.
     *
     * @return {@code molecule} itself if it counted none
     * @throws IllegalArgumentException if an atom declares a chirality while counting any number of hydrogens but one
     */
    public static Molecule asAtoms(Molecule molecule)
    {
        List<Atom> atoms = molecule.atoms();

        Map<Atom, Integer> counted = new IdentityHashMap<>();
        int total = 0;
        for (Atom atom : atoms)
        {
            int count = molecule.totalHydrogenCount(atom);
            counted.put(atom, count);
            total += count;
        }

        if (total == 0)
        {
            return molecule;
        }

        Map<Atom, Atom> replacements = new IdentityHashMap<>();
        for (Atom atom : atoms)
        {
            replacements.put(atom, counted.get(atom) == 0 ? atom : emptied(atom));
        }

        List<Atom> hydrogens = new ArrayList<>(total);
        List<Atom> owners = new ArrayList<>(total);
        for (Atom atom : atoms)
        {
            molecule.hydrogenIsotopeCounts(atom).forEach((massNumber, count) ->
            {
                for (int each = 0; each < count; each++)
                {
                    hydrogens.add(hydrogen(massNumber));
                    owners.add(atom);
                }
            });
        }

        Molecule.Builder builder = new Molecule.Builder();
        atoms.forEach(atom -> builder.addAtom(replacements.get(atom)));
        hydrogens.forEach(builder::addAtom);

        for (Bond bond : molecule.bonds())
        {
            builder.addBond(replacements.get(bond.first()), replacements.get(bond.second()), bond.order());
        }

        // the new bonds trail every original one, leaving each double bond's reference substituent where it was
        for (int each = 0; each < hydrogens.size(); each++)
        {
            builder.addBond(replacements.get(owners.get(each)), hydrogens.get(each), BondOrder.SINGLE);
        }

        for (Atom atom : atoms)
        {
            Optional<Chirality> declared = molecule.chiralityOf(atom);
            declared.ifPresent(chirality -> builder.setChirality(replacements.get(atom), moved(molecule, atom, counted.get(atom), chirality)));
        }

        for (Bond bond : molecule.bonds())
        {
            molecule.doubleBondStereoOf(bond).ifPresent(stereo -> builder.setDoubleBondStereo(replacements.get(bond.first()), replacements.get(bond.second()), stereo));
        }

        return builder.build();
    }

    /** Returns each atom that would take a count, by reference, with the hydrogens {@link #asCounts(Molecule)} would absorb into it. */
    public static Map<Atom, List<Atom>> absorbedBy(Molecule molecule)
    {
        Map<Atom, List<Atom>> absorbed = new IdentityHashMap<>();
        for (Atom atom : molecule.atoms())
        {
            Atom owner = ownerIfCountable(molecule, atom);
            if (owner != null)
            {
                absorbed.computeIfAbsent(owner, ignored -> new ArrayList<>()).add(atom);
            }
        }

        return absorbed;
    }

    /**
     * Rewrites a molecule so that the hydrogens a count can account for are no longer atoms.
     * <p>
     * A hydrogen is absorbed only if it is uncharged, unlabelled, holds no hydrogens, declares no chirality and hangs
     * off one non-hydrogen by a single bond, so hydrides, bridging hydrogens, dihydrogen and deuterium stay atoms.
     * <p>
     * A count is written only where the valence would infer something else or the owner needs the slot for a chirality or brackets.
     *
     * @return {@code molecule} itself if it has none
     * @throws IllegalArgumentException if a stereocentre would declare a chirality against more than one counted hydrogen
     */
    public static Molecule asCounts(Molecule molecule)
    {
        Map<Atom, List<Atom>> absorbed = absorbedBy(molecule);
        Map<Atom, Atom> ownerOf = new IdentityHashMap<>();
        absorbed.forEach((owner, hydrogens) -> hydrogens.forEach(hydrogen -> ownerOf.put(hydrogen, owner)));

        if (ownerOf.isEmpty())
        {
            return molecule;
        }

        List<Atom> kept = molecule.atoms().stream().filter(atom -> !ownerOf.containsKey(atom)).toList();

        // only what the valence infers once the hydrogens are gone shows whether a written count adds anything
        Map<Atom, Atom> inferring = new IdentityHashMap<>();
        kept.forEach(atom -> inferring.put(atom, inferring(atom)));
        Molecule inferred = rebuilding(molecule, kept, inferring, ownerOf).build();

        Map<Atom, Atom> replacements = new IdentityHashMap<>();
        for (Atom atom : kept)
        {
            int total = molecule.totalHydrogenCount(atom) + absorbed.getOrDefault(atom, List.of()).size();

            // brackets keep only the hydrogens they are told of, unlike a labelled hydrogen, which is written as an atom
            boolean bracketed = atom.charge() != 0 || atom.isotope().isPresent() || atom.atomClass().isPresent() || molecule.chiralityOf(atom).isPresent();
            boolean inferrable = !bracketed && total == inferred.implicitHydrogenCount(inferring.get(atom));

            replacements.put(atom, counting(atom, inferrable ? OptionalInt.empty() : OptionalInt.of(total), atom.hydrogenIsotopes()));
        }

        Molecule.Builder builder = rebuilding(molecule, kept, replacements, ownerOf);

        for (Atom atom : kept)
        {
            Optional<Chirality> declared = molecule.chiralityOf(atom);
            declared.ifPresent(chirality -> builder.setChirality(replacements.get(atom), returned(molecule, atom, absorbed.getOrDefault(atom, List.of()), chirality)));
        }

        for (Bond bond : molecule.bonds())
        {
            molecule.doubleBondStereoOf(bond).ifPresent(stereo -> builder.setDoubleBondStereo(replacements.get(bond.first()), replacements.get(bond.second()), remeasured(molecule, bond, ownerOf, stereo)));
        }

        return builder.build();
    }

    /** Adds the kept atoms and the bonds between them in their original order, which is the order a chirality is declared against. */
    private static Molecule.Builder rebuilding(Molecule molecule, List<Atom> kept, Map<Atom, Atom> mapping, Map<Atom, Atom> absorbing)
    {
        Molecule.Builder builder = new Molecule.Builder();
        kept.forEach(atom -> builder.addAtom(mapping.get(atom)));

        for (Bond bond : molecule.bonds())
        {
            if (!absorbing.containsKey(bond.first()) && !absorbing.containsKey(bond.second()))
            {
                builder.addBond(mapping.get(bond.first()), mapping.get(bond.second()), bond.order());
            }
        }
        return builder;
    }

    /** Returns the atom it would be counted on, or {@code null} if a count cannot say everything this atom does. */
    private static Atom ownerIfCountable(Molecule molecule, Atom atom)
    {
        if (!atom.element().equals("H") || atom.aromatic() || atom.charge() != 0 || atom.isotope().isPresent() || atom.atomClass().isPresent() || molecule.chiralityOf(atom).isPresent())
        {
            return null;
        }

        List<Bond> bonds = molecule.bondsOf(atom);
        if (bonds.size() != 1 || bonds.getFirst().order() != BondOrder.SINGLE || molecule.totalHydrogenCount(atom) != 0)
        {
            return null;
        }

        Atom owner = bonds.getFirst().getOther(atom);

        // absorbing both halves of dihydrogen would leave nothing to count them on
        return owner.element().equals("H") ? null : owner;
    }

    private static Atom emptied(Atom atom)
    {
        // a declared zero, not an absent count, or an implicit hydrogen would appear
        return new Atom(atom.element(), atom.aromatic(), atom.charge(), atom.isotope(), OptionalInt.of(0), Map.of(), atom.atomClass());
    }

    private static Atom inferring(Atom atom)
    {
        return new Atom(atom.element(), atom.aromatic(), atom.charge(), atom.isotope(), OptionalInt.empty(), Map.of(), atom.atomClass());
    }

    /** Returns the atom carrying the count, which is empty to leave it to the valence. */
    private static Atom counting(Atom atom, OptionalInt hydrogenCount, Map<Integer, Integer> hydrogenIsotopes)
    {
        return new Atom(atom.element(), atom.aromatic(), atom.charge(), atom.isotope(), hydrogenCount, hydrogenIsotopes, atom.atomClass());
    }

    private static Atom hydrogen(int massNumber)
    {
        Atom.Builder hydrogen = Atom.builder("H");
        return massNumber == 1 ? hydrogen.build() : hydrogen.isotope(massNumber).build();
    }

    /**
     * Re-expresses a stereocentre's chirality for the neighbour order it has once its counted hydrogen is a bond.
     *
     * @throws IllegalArgumentException if the declaration cannot be expressed once the hydrogens are atoms
     */
    private static Chirality moved(Molecule molecule, Atom atom, int hydrogens, Chirality declared)
    {
        if (hydrogens == 0)
        {
            return declared;
        }

        if (hydrogens > 1 || !molecule.hasImplicitHydrogenSlot(atom))
        {
            throw new IllegalArgumentException("Atom declares a chirality that its " + hydrogens + " counted hydrogens cannot be expressed against: " + atom);
        }

        // the hydrogen led the order and its bond now trails, crossing one neighbour per bond, each flipping the parity
        return molecule.bondsOf(atom).size() % 2 == 0 ? declared : declared.flip();
    }

    /**
     * Re-expresses a stereocentre's chirality for the neighbour order it has once its bonded hydrogen is a count.
     *
     * @throws IllegalArgumentException if the declaration cannot be expressed once the hydrogens are a count
     */
    private static Chirality returned(Molecule molecule, Atom atom, List<Atom> absorbed, Chirality declared)
    {
        if (absorbed.isEmpty())
        {
            return declared;
        }

        int total = molecule.totalHydrogenCount(atom) + absorbed.size();
        if (total > 1)
        {
            throw new IllegalArgumentException("Atom declares a chirality that its " + total + " counted hydrogens would not be expressible against: " + atom);
        }

        List<Bond> bonds = molecule.bondsOf(atom);
        int from = 0;
        while (bonds.get(from).getOther(atom) != absorbed.getFirst())
        {
            from++;
        }

        // the slot the hydrogen becomes leads the order, so it crosses one neighbour per place, flipping parity on each 'move'
        return from % 2 == 0 ? declared : declared.flip();
    }

    /** Re-expresses a double bond's configuration for the substituents it is measured from once the hydrogens are counts. */
    private static DoubleBondStereo remeasured(Molecule molecule, Bond bond, Map<Atom, Atom> absorbing, DoubleBondStereo declared)
    {
        boolean first = measuresFromElsewhere(molecule, bond, bond.first(), absorbing);
        boolean second = measuresFromElsewhere(molecule, bond, bond.second(), absorbing);

        // changing one end's reference swaps the configuration and changing both swaps it back
        return first ^ second ? declared.flip() : declared;
    }

    /** Returns whether the endpoint will be measured from a different substituent once the hydrogens are counts. */
    private static boolean measuresFromElsewhere(Molecule molecule, Bond doubleBond, Atom endpoint, Map<Atom, Atom> absorbing)
    {
        NeighbourReference measured = molecule.declaredReference(doubleBond, endpoint);

        for (Bond candidate : molecule.bondsOf(endpoint))
        {
            if (candidate != doubleBond && !absorbing.containsKey(candidate.getOther(endpoint)))
            {
                return measured != candidate;
            }
        }

        // every other substituent has gone, and the endpoint was already measured from the hydrogen
        return false;
    }
}
