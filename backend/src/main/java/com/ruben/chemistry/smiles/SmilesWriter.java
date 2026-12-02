package com.ruben.chemistry.smiles;

import com.ruben.chemistry.canonical.CanonicalRanker;
import com.ruben.chemistry.canonical.Ranker;
import com.ruben.chemistry.canonical.Ranking;
import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.BondDirection;
import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.core.Chirality;
import com.ruben.chemistry.core.DoubleBondStereo;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.core.NeighbourReference;
import com.ruben.chemistry.util.IdentitySet;
import com.ruben.chemistry.util.Span;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Serialises a {@link Molecule} to a SMILES string, in insertion order unless a {@link Ranker} is set via {@link #setRanker}.
 */
public final class SmilesWriter
{
    private final Molecule molecule;

    /** The atoms reached so far by the traversal in progress; cleared between the two passes. */
    private final Set<Atom> visited = IdentitySet.of();

    /** The ring-closure number given to each bond written as a pair of digits rather than traversed. */
    private final Map<Bond, Integer> ringNumberOfBond = new IdentityHashMap<>();

    /** The ring-closure bonds to write digits for at each atom, in the order they were found. */
    private final Map<Atom, List<Bond>> ringBondsOfAtom = new IdentityHashMap<>();

    /** The bond each atom was first reached by, which is the bond written before it. */
    private final Map<Atom, Bond> arrivingBondOf = new IdentityHashMap<>();

    /** Which endpoint of each ring-closure bond is written first, i.e. opens the ring. */
    private final Map<Bond, Atom> openingAtomOfRingBond = new IdentityHashMap<>();

    /** The direction character chosen for each bond acting as a double bond's reference. */
    private final Map<Bond, BondDirection> directionOf = new IdentityHashMap<>();

    /** Where each atom's own token was written. */
    private final Map<Atom, Span> atomSpans = new IdentityHashMap<>();

    /** Where each bond was written, by bond identity. */
    private final Map<Bond, List<Span>> bondSpans = new IdentityHashMap<>();

    private int nextRingNumber = 1;
    private boolean renderChirality = true;
    private boolean renderDoubleBondStereo = true;
    private Ranker ranker;

    /** The ranking for this write, or {@code null} when writing in insertion order. */
    private Ranking ranking;

    public SmilesWriter(Molecule molecule)
    {
        this.molecule = molecule;
    }

    /** Where each atom was written by the last {@link #write()}. */
    public Map<Atom, Span> atomSpans()
    {
        return Collections.unmodifiableMap(atomSpans);
    }

    /** Where each bond was written by the last {@link #write()}: its symbol if shown, or a ring-closure token at each end. */
    public Map<Bond, List<Span>> bondSpans()
    {
        return Collections.unmodifiableMap(bondSpans);
    }

    public boolean isRenderChirality()
    {
        return renderChirality;
    }

    public SmilesWriter setRenderChirality(boolean renderChirality)
    {
        this.renderChirality = renderChirality;
        return this;
    }

    public boolean isRenderDoubleBondStereo()
    {
        return renderDoubleBondStereo;
    }

    public SmilesWriter setRenderDoubleBondStereo(boolean renderDoubleBondStereo)
    {
        this.renderDoubleBondStereo = renderDoubleBondStereo;
        return this;
    }

    /** The ranker driving atom and branch order, or {@code null} for insertion order. */
    public Ranker getRanker()
    {
        return ranker;
    }

    /** Sets the ranker for deterministic ordering, or {@code null} for insertion order. */
    public SmilesWriter setRanker(Ranker ranker)
    {
        this.ranker = ranker;
        return this;
    }

    /** Writes a molecule in insertion order, with disconnected fragments separated by {@code .}. */
    public static String write(Molecule molecule)
    {
        return new SmilesWriter(molecule).write();
    }

    /** Writes a molecule ordered by a {@link CanonicalRanker}. */
    public static String writeCanonical(Molecule molecule)
    {
        return new SmilesWriter(molecule).setRanker(new CanonicalRanker()).write();
    }

    public String write()
    {
        ranking = ranker == null ? null : ranker.rank(molecule);

        molecule.atoms().forEach(atom -> ringBondsOfAtom.put(atom, new ArrayList<>()));
        bondSpans.clear();

        // first pass: assign ring numbers
        for (Atom atom : rootAtoms())
        {
            if (!visited.contains(atom))
            {
                discoverRingClosures(atom, null);
            }
        }

        if (renderDoubleBondStereo)
        {
            assignDirectionalSymbols();
        }

        // second pass: emit text
        visited.clear();

        StringBuilder text = new StringBuilder();
        for (Atom atom : rootAtoms())
        {
            // an unvisited atom belongs to a fragment nothing written so far reaches
            if (!visited.contains(atom))
            {
                if (!text.isEmpty())
                {
                    text.append('.');
                }
                writeAtom(atom, null, text);
            }
        }
        return text.toString();
    }

    /** The molecule's atoms, in the order fragments are visited and rooted. */
    private List<Atom> rootAtoms()
    {
        if (ranking == null)
        {
            return molecule.atoms();
        }
        return ranking.atomsByAscendingRank();
    }

    /** The atom's incident bonds, in the order they are considered as branches. */
    private List<Bond> orderedBondsOf(Atom atom)
    {
        List<Bond> bonds = molecule.bondsOf(atom);
        return ranking == null ? bonds : Ranking.bondsByAscendingRank(ranking, atom, bonds);
    }

    /**
     * Depth-first traversal assigning ring numbers to back-edge bonds, those outside the spanning tree of each fragment.
     *
     * @param arrivingBond the bond traversed to reach {@code atom}, or {@code null} for a root atom
     */
    private void discoverRingClosures(Atom atom, Bond arrivingBond)
    {
        visited.add(atom);
        if (arrivingBond != null)
        {
            arrivingBondOf.put(atom, arrivingBond);
        }

        for (Bond bond : orderedBondsOf(atom))
        {
            if (bond == arrivingBond)
            {
                continue;
            }

            Atom neighbour = bond.getOther(atom);
            if (visited.contains(neighbour))
            {
                // reached earlier by a different path, so this bond closes a ring
                if (!ringNumberOfBond.containsKey(bond))
                {
                    ringNumberOfBond.put(bond, nextRingNumber++);
                    ringBondsOfAtom.get(atom).add(bond);
                    ringBondsOfAtom.get(neighbour).add(bond);
                    // the neighbour was written first, so it opens the ring
                    openingAtomOfRingBond.put(bond, neighbour);
                }
            }
            else
            {
                discoverRingClosures(neighbour, bond);
            }
        }
    }

    /**
     * Assigns a {@code '/'} or {@code '\'} to each stereo double bond's reference bond (see {@link #referenceBondFor}).
     *
     * @throws IllegalStateException if two declared configurations cannot both be satisfied by one reference bond they share
     */
    private void assignDirectionalSymbols()
    {
        for (Bond bond : molecule.bonds())
        {
            Optional<DoubleBondStereo> declared = molecule.doubleBondStereoOf(bond);
            if (declared.isEmpty())
            {
                continue;
            }

            Bond firstReference = referenceBondFor(bond, bond.first());
            Bond secondReference = referenceBondFor(bond, bond.second());
            if (firstReference == null || secondReference == null)
            {
                // one endpoint has no substituent to carry a direction symbol
                continue;
            }

            boolean sameSide = molecule.doubleBondStereoOf(bond, firstReference, secondReference).orElseThrow() == DoubleBondStereo.SAME_SIDE;
            reconcile(bond.first(), firstReference, bond.second(), secondReference, sameSide);
        }
    }

    /** Finds the bond to carry a direction symbol for one side of a stereo double bond, or {@code null} if none is available. */
    private Bond referenceBondFor(Bond doubleBond, Atom atom)
    {
        // prefer a non-ring bond, else a ring bond
        Bond ringFallback = null;
        for (Bond candidate : orderedBondsOf(atom))
        {
            if (candidate == doubleBond)
            {
                continue;
            }
            if (!ringNumberOfBond.containsKey(candidate))
            {
                return candidate;
            }
            if (ringFallback == null)
            {
                ringFallback = candidate;
            }
        }
        return ringFallback;
    }

    /**
     * Assigns or checks two reference bonds' directions so that, traced outward from their stereocentres, they are equal if {@code sameSide} and differ otherwise.
     *
     * @throws IllegalStateException if both references are already assigned and don't satisfy {@code sameSide}
     */
    private void reconcile(Atom firstAtom, Bond firstReference, Atom secondAtom, Bond secondReference, boolean sameSide)
    {
        // conjugated double bonds share reference bonds, so a character may already be fixed
        // and neither is assigned yet, so start the chain arbitrarily
        if (!directionOf.containsKey(firstReference) && !directionOf.containsKey(secondReference))
        {
            directionOf.put(firstReference, BondDirection.SLASH);
        }
        // firstReference is unassigned, so derive it from secondReference
        if (!directionOf.containsKey(firstReference))
        {
            BondDirection secondOutward = reorient(secondReference, secondAtom, directionOf.get(secondReference));
            BondDirection firstOutward = sameSide ? secondOutward : secondOutward.flip();
            directionOf.put(firstReference, reorient(firstReference, firstAtom, firstOutward));
        }
        // only secondReference is unassigned, so derive it from firstReference
        else if (!directionOf.containsKey(secondReference))
        {
            BondDirection firstOutward = reorient(firstReference, firstAtom, directionOf.get(firstReference));
            BondDirection secondOutward = sameSide ? firstOutward : firstOutward.flip();
            directionOf.put(secondReference, reorient(secondReference, secondAtom, secondOutward));
        }

        // both are assigned, so verify they satisfy sameSide
        BondDirection firstOutward = reorient(firstReference, firstAtom, directionOf.get(firstReference));
        BondDirection secondOutward = reorient(secondReference, secondAtom, directionOf.get(secondReference));
        if ((firstOutward == secondOutward) != sameSide)
        {
            throw new IllegalStateException("Bond " + firstReference + " and bond " + secondReference
                + " cannot both carry a direction satisfying every declared double bond configuration they are a reference for");
        }
    }

    /**
     * Converts a reference bond's direction between its written and "outward" forms, traced from the stereocentre {@code atom}.
     *
     * @param atom the endpoint of {@code reference} whose perspective {@code direction} is relative to
     */
    private BondDirection reorient(Bond reference, Atom atom, BondDirection direction)
    {
        return isWrittenFirst(reference, atom) ? direction : direction.flip();
    }

    /** Whether {@code atom} is written first for {@code reference}'s occurrence. */
    private boolean isWrittenFirst(Bond reference, Atom atom)
    {
        Atom openingAtom = openingAtomOfRingBond.get(reference);
        if (openingAtom != null)
        {
            return openingAtom == atom;
        }
        return arrivingBondOf.get(atom) != reference;
    }

    /**
     * Depth-first traversal emitting SMILES text, in the same atom order as {@link #discoverRingClosures}.
     *
     * @param arrivingBond the bond traversed to reach {@code atom}, or {@code null} for a root atom
     * @param text appended to in place
     */
    private void writeAtom(Atom atom, Bond arrivingBond, StringBuilder text)
    {
        visited.add(atom);

        if (arrivingBond != null)
        {
            int symbolStart = text.length();
            text.append(bondSymbolPrefix(arrivingBond));
            if (text.length() > symbolStart)
            {
                bondSpans.put(arrivingBond, List.of(new Span(symbolStart, text.length())));
            }
        }

        // ring bonds are written as numbers, so they are not branches
        List<Bond> branches = new ArrayList<>();
        for (Bond bond : orderedBondsOf(atom))
        {
            if (bond == arrivingBond || ringNumberOfBond.containsKey(bond))
            {
                continue;
            }
            branches.add(bond);
        }

        List<Atom> labelledHydrogens = labelledHydrogensOf(atom);
        int expanded = labelledHydrogens.size();
        List<String> closures = ringClosureTokens(atom);
        int start = text.length();
        text.append(asWritten(atom, expanded)
            .toString(closures, resolveChirality(atom, arrivingBond, branches, expanded)));
        int closuresLength = closures.stream().mapToInt(String::length).sum();
        int closuresStart = text.length() - closuresLength;
        atomSpans.put(atom, new Span(start, closuresStart));
        recordRingClosureSpans(atom, closures, closuresStart);

        // all but the last branch are bracketed so the chain can resume from this atom
        int remaining = expanded + branches.size();
        for (Atom hydrogen : labelledHydrogens)
        {
            remaining--;
            if (remaining == 0)
            {
                text.append(hydrogen);
            }
            else
            {
                text.append('(').append(hydrogen).append(')');
            }
        }

        for (int i = 0; i < branches.size(); i++)
        {
            Bond bond = branches.get(i);
            Atom neighbour = bond.getOther(atom);
            boolean isLastBranch = i == branches.size() - 1;

            if (isLastBranch)
            {
                writeAtom(neighbour, bond, text);
            }
            else
            {
                text.append('(');
                writeAtom(neighbour, bond, text);
                text.append(')');
            }
        }
    }

    /** One atom per labelled hydrogen of {@code atom}, ascending by mass number. */
    private List<Atom> labelledHydrogensOf(Atom atom)
    {
        List<Atom> hydrogens = new ArrayList<>();
        atom.hydrogenIsotopes().forEach((massNumber, count) ->
        {
            for (int i = 0; i < count; i++)
            {
                hydrogens.add(Atom.builder("H").isotope(massNumber).build());
            }
        });
        return hydrogens;
    }

    /** Strips the {@code expanded} hydrogens being written as their own atoms out of an atom's token. */
    private Atom asWritten(Atom atom, int expanded)
    {
        if (expanded == 0)
        {
            return atom;
        }

        // each expanded hydrogen becomes a bond, so an inferred count drops by itself
        OptionalInt hydrogenCount = atom.hydrogenCount().isPresent()
            ? OptionalInt.of(atom.hydrogenCount().getAsInt() - expanded)
            : OptionalInt.empty();

        return Atom.builder(atom.element())
            .aromatic(atom.aromatic())
            .charge(atom.charge())
            .isotope(atom.isotope())
            .hydrogenCount(hydrogenCount)
            .atomClass(atom.atomClass())
            .build();
    }

    /**
     * Resolves the chirality to render for a stereocentre, reprojected from {@link Molecule}'s fixed neighbour order onto the written order.
     *
     * @param branches the bonds written as this atom's branches, in emission order
     * @param expanded how many of {@code atom}'s hydrogens are written as atoms of their own
     * @return the chirality to render, or {@code null} if {@code atom} is not a stereocentre or rendering is disabled
     */
    private Chirality resolveChirality(Atom atom, Bond arrivingBond, List<Bond> branches, int expanded)
    {
        if (!renderChirality)
        {
            return null;
        }

        int hydrogens = atom.hydrogenCount().orElse(0);
        // an expanded hydrogen is written after the ring bonds
        boolean hydrogenWrittenAsAtom = hydrogens > 0 && hydrogens == expanded;

        List<NeighbourReference> writtenOrder = new ArrayList<>();
        // start from our arrival
        if (arrivingBond != null)
        {
            writtenOrder.add(arrivingBond);
        }
        // then any implicit hydrogens still written inside the atom's own token
        if (hydrogens > 0 && !hydrogenWrittenAsAtom)
        {
            writtenOrder.add(Molecule.IMPLICIT_HYDROGEN);
        }
        // then any ring bonds
        writtenOrder.addAll(ringBondsOfAtom.get(atom));
        // then any hydrogen written as an atom of its own
        if (hydrogenWrittenAsAtom)
        {
            writtenOrder.add(Molecule.IMPLICIT_HYDROGEN);
        }
        // then any branches
        writtenOrder.addAll(branches);

        return molecule.chiralityOf(atom, writtenOrder).orElse(null);
    }

    /** Builds the pre-formatted ring-closure tokens to append after an atom's own token, in a stable order. */
    private List<String> ringClosureTokens(Atom atom)
    {
        return ringBondsOfAtom.get(atom).stream()
            .map(bond ->
            {
                int ringNumber = ringNumberOfBond.get(bond);
                String digits = ringNumber >= 10 ? "%" + ringNumber : String.valueOf(ringNumber);
                return ringBondSymbolPrefix(bond, atom) + digits;
            })
            .toList();
    }

    /**
     * Records where an atom's ring-closure tokens were written, each being one end of a ring bond.
     *
     * @param closures the tokens, in the order {@link #ringClosureTokens} returned them
     * @param start where the first was written
     */
    private void recordRingClosureSpans(Atom atom, List<String> closures, int start)
    {
        List<Bond> ringBonds = ringBondsOfAtom.get(atom);
        int position = start;
        for (int index = 0; index < closures.size(); index++)
        {
            int end = position + closures.get(index).length();
            bondSpans.computeIfAbsent(ringBonds.get(index), bond -> new ArrayList<>()).add(new Span(position, end));
            position = end;
        }
    }

    /** The symbol to prefix a bond with, or empty if its order is the one its atoms imply. */
    private String bondSymbolPrefix(Bond bond)
    {
        BondDirection direction = directionOf.get(bond);
        if (direction != null)
        {
            return String.valueOf(direction.symbol());
        }
        BondOrder defaultOrder = BondOrder.inferredBetween(bond.first(), bond.second());
        return bond.order() == defaultOrder ? "" : String.valueOf(bond.order().symbol());
    }

    /**
     * Like {@link #bondSymbolPrefix}, but flips the direction at the ring-closing end so alternating
     * {@code '/'}/{@code '\'} keeps alternating, e.g. {@code C/1=C/C=C\C=C/C=C\1}.
     *
     * @param atom the ring-opening or ring-closing endpoint currently being written
     */
    private String ringBondSymbolPrefix(Bond bond, Atom atom)
    {
        BondDirection direction = directionOf.get(bond);
        if (direction == null)
        {
            return bondSymbolPrefix(bond);
        }
        boolean isOpeningOccurrence = openingAtomOfRingBond.get(bond) == atom;
        return String.valueOf((isOpeningOccurrence ? direction : direction.flip()).symbol());
    }
}
