package com.ruben.chemistry.notation;

import com.ruben.chemistry.core.BondDirection;
import com.ruben.chemistry.core.DoubleBondStereo;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Collects a structure's double bonds and directional single bonds while it is parsed, and declares each double bond's stereo once both flanking directions are known.
 */
public final class StereoTracker<A>
{
    /** Receives a double bond's configuration once it can be worked out. */
    @FunctionalInterface
    public interface StereoDeclarer<A>
    {
        /** @param stereo the configuration, relative to each endpoint's default reference substituent */
        void declare(A first, A second, DoubleBondStereo stereo);
    }

    private final StereoDeclarer<A> declarer;

    /** Each atom's neighbours in written order, which stereo is declared against. */
    private final Map<A, List<A>> substituentOrderOf = new IdentityHashMap<>();

    /** The other endpoint of each double bond, by either of its atoms. */
    private final Map<A, A> doubleBondPartnerOf = new IdentityHashMap<>();

    /** Each atom's written bond positions, in the order the bonds were recorded. */
    private final Map<A, List<Integer>> writtenPlacesOf = new IdentityHashMap<>();

    /** Bonds written so far per atom. */
    private final Map<A, Integer> placesTakenBy = new IdentityHashMap<>();

    /** The directional bond recorded against each atom, as one half of a double bond's stereo. */
    private final Map<A, DirectionalEdge<A>> directionalEdgeOf = new IdentityHashMap<>();

    public StereoTracker(StereoDeclarer<A> declarer)
    {
        this.declarer = declarer;
    }

    /**
     * Records a bond just parsed between two atoms.
     *
     * @param isDoubleBond whether a configuration can be declared for it
     */
    public void recordBond(A writtenFirst, A writtenSecond, boolean isDoubleBond)
    {
        record(writtenFirst, takePlace(writtenFirst), writtenSecond, isDoubleBond);
    }

    /**
     * Opens a ring bond at an atom, fixing its position among the atom's bonds.
     *
     * @return the bond's position, to pass back to {@link #recordRingBond}
     */
    public int openRingBond(A atom)
    {
        return takePlace(atom);
    }

    /**
     * Records a closed ring bond.
     *
     * @param openingPlace what {@link #openRingBond} returned
     */
    public void recordRingBond(A opening, int openingPlace, A closing, boolean isDoubleBond)
    {
        record(opening, openingPlace, closing, isDoubleBond);
    }

    /** Whether the atom's recorded bond order is an odd permutation of its written order, reversing chirality. */
    public boolean isOddlyReordered(A atom)
    {
        List<Integer> places = writtenPlacesOf.getOrDefault(atom, List.of());
        boolean odd = false;
        for (int first = 0; first < places.size(); first++)
        {
            for (int second = first + 1; second < places.size(); second++)
            {
                odd ^= places.get(first) > places.get(second);
            }
        }
        return odd;
    }

    /**
     * Records a directional single bond between two just-bonded atoms and declares any double bond that now has both directions.
     *
     * @return {@code false} if it contradicts a direction already recorded at either atom, in which case nothing is recorded
     */
    public boolean recordDirection(A writtenFirst, A writtenSecond, BondDirection direction)
    {
        DirectionalEdge<A> firstEdge = new DirectionalEdge<>(writtenSecond, direction, true);
        DirectionalEdge<A> secondEdge = new DirectionalEdge<>(writtenFirst, direction, false);
        if (!agreesWithRecorded(writtenFirst, firstEdge) || !agreesWithRecorded(writtenSecond, secondEdge))
        {
            return false;
        }

        directionalEdgeOf.put(writtenFirst, firstEdge);
        directionalEdgeOf.put(writtenSecond, secondEdge);

        reconcileIfDoubleBondAtom(writtenFirst);
        reconcileIfDoubleBondAtom(writtenSecond);
        return true;
    }

    /**
     * Records a direction written at one occurrence of a ring-closure bond and declares any double bond that now has both directions.
     *
     * @return {@code false} if it contradicts a direction already recorded at {@code atom}, in which case nothing is recorded
     */
    public boolean recordRingClosureDirection(A atom, A other, BondDirection direction)
    {
        // the symbol sits beside its own atom's occurrence, so that atom is written first
        DirectionalEdge<A> edge = new DirectionalEdge<>(other, direction, true);
        if (!agreesWithRecorded(atom, edge))
        {
            return false;
        }

        directionalEdgeOf.put(atom, edge);

        reconcileIfDoubleBondAtom(atom);
        reconcileIfDoubleBondAtom(other);
        return true;
    }

    /** Returns whether a direction about to be recorded agrees with the one already recorded at the atom. */
    private boolean agreesWithRecorded(A atom, DirectionalEdge<A> edge)
    {
        DirectionalEdge<A> recorded = directionalEdgeOf.get(atom);
        if (recorded == null)
        {
            return true;
        }
        boolean sameSubstituent = recorded.other() == edge.other();
        return sameSubstituent == (outwardDirection(recorded) == outwardDirection(edge));
    }

    /** Returns the edge's direction as if written from its atom outwards. */
    private BondDirection outwardDirection(DirectionalEdge<A> edge)
    {
        return edge.thisAtomWrittenFirst() ? edge.direction() : edge.direction().flip();
    }

    /**
     * Records a bond at both atoms, as the latest written at the second.
     *
     * @param firstPlace the bond's written position among the first atom's bonds
     */
    private void record(A writtenFirst, int firstPlace, A writtenSecond, boolean isDoubleBond)
    {
        recordSubstituent(writtenFirst, writtenSecond, firstPlace);
        recordSubstituent(writtenSecond, writtenFirst, takePlace(writtenSecond));

        if (isDoubleBond)
        {
            doubleBondPartnerOf.put(writtenFirst, writtenSecond);
            doubleBondPartnerOf.put(writtenSecond, writtenFirst);
        }
    }

    /**
     * Records {@code other} as a substituent of {@code atom}, in recorded order.
     *
     * @param place the bond's written position among the atom's bonds
     */
    private void recordSubstituent(A atom, A other, int place)
    {
        substituentOrderOf.computeIfAbsent(atom, ignored -> new ArrayList<>()).add(other);
        writtenPlacesOf.computeIfAbsent(atom, ignored -> new ArrayList<>()).add(place);
    }

    /** Returns the atom's next bond position, from zero. */
    private int takePlace(A atom)
    {
        return placesTakenBy.merge(atom, 1, Integer::sum) - 1;
    }

    /** Completes the atom's double bond declaration if it is a double bond endpoint. */
    private void reconcileIfDoubleBondAtom(A atom)
    {
        A partner = doubleBondPartnerOf.get(atom);
        if (partner != null)
        {
            tryReconcileDoubleBondStereo(atom, partner);
        }
    }

    /** Declares the double bond's stereo from its two flanking directional edges, reprojected onto the default references. */
    private void tryReconcileDoubleBondStereo(A first, A second)
    {
        DirectionalEdge<A> firstEdge = directionalEdgeOf.get(first);
        DirectionalEdge<A> secondEdge = directionalEdgeOf.get(second);
        // one side alone says nothing, the other may be written later
        if (firstEdge == null || secondEdge == null)
        {
            return;
        }

        // directions pointing away from the double bond agree when on the same side
        BondDirection firstOutward = outwardDirection(firstEdge);
        BondDirection secondOutward = outwardDirection(secondEdge);
        DoubleBondStereo relativeToEdges = firstOutward == secondOutward ? DoubleBondStereo.SAME_SIDE : DoubleBondStereo.OPPOSITE_SIDE;

        // stored relative to each endpoint's default reference, so swapping one flips it
        A firstDefault = defaultSubstituentOf(first, second);
        A secondDefault = defaultSubstituentOf(second, first);
        boolean flipped = (firstEdge.other() != firstDefault) ^ (secondEdge.other() != secondDefault);

        declarer.declare(first, second, flipped ? relativeToEdges.flip() : relativeToEdges);
    }

    /** Returns the atom's first substituent other than {@code excluding}, or {@code null} if none (its default reference is then implicit hydrogen). */
    private A defaultSubstituentOf(A atom, A excluding)
    {
        return substituentOrderOf.getOrDefault(atom, List.of()).stream()
            .filter(candidate -> candidate != excluding)
            .findFirst()
            .orElse(null);
    }

    /** One atom's end of a directional single bond. */
    private record DirectionalEdge<A>(A other, BondDirection direction, boolean thisAtomWrittenFirst)
    {
    }
}
