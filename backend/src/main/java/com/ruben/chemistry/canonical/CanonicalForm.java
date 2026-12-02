package com.ruben.chemistry.canonical;

import com.ruben.chemistry.core.Stereochemistry;

import java.util.Arrays;
import java.util.List;

/** A molecule's atoms in canonical order, equal for isomorphic molecules, stereochemistry included. */
public final class CanonicalForm implements Comparable<CanonicalForm>
{
    /** The distinct invariants of one molecule, in ascending order. */
    private final List<AtomInvariant> invariants;

    /** Which of {@link #invariants} the atom at each rank carries. */
    private final int[] invariantByRank;

    /** The parity the atom at each rank declares, as {@link Stereochemistry#parityCodeOf} encodes it. */
    private final int[] parityByRank;

    /** Where each rank's bond keys begin in {@link #keys}, one entry longer than the molecule. */
    private final int[] keyOffset;

    /** Every atom's bond keys, each atom's own run sorted, the runs in rank order. */
    private final long[] keys;

    CanonicalForm(List<AtomInvariant> invariants, int[] invariantByRank, int[] parityByRank, int[] keyOffset, long[] keys)
    {
        this.invariants = invariants;
        this.invariantByRank = invariantByRank;
        this.parityByRank = parityByRank;
        this.keyOffset = keyOffset;
        this.keys = keys;
    }

    public int atomCount()
    {
        return invariantByRank.length;
    }

    /** Returns the own properties of the atom at a rank, counted from zero. */
    public AtomInvariant invariantAt(int rank)
    {
        return invariants.get(invariantByRank[rank]);
    }

    @Override
    public int compareTo(CanonicalForm other)
    {
        int byAtomCount = Integer.compare(atomCount(), other.atomCount());
        if (byAtomCount != 0)
        {
            return byAtomCount;
        }

        // forms of one molecule share an invariant table, so positions can stand for invariants
        boolean sharedInvariants = invariants == other.invariants;

        for (int rank = 0; rank < invariantByRank.length; rank++)
        {
            int byInvariant = sharedInvariants
                ? Integer.compare(invariantByRank[rank], other.invariantByRank[rank])
                : invariantAt(rank).compareTo(other.invariantAt(rank));
            if (byInvariant != 0)
            {
                return byInvariant;
            }

            int byParity = Integer.compare(parityByRank[rank], other.parityByRank[rank]);
            if (byParity != 0)
            {
                return byParity;
            }

            int byBonds = compareKeys(other, rank);
            if (byBonds != 0)
            {
                return byBonds;
            }
        }
        return 0;
    }

    @Override
    public boolean equals(Object other)
    {
        return this == other || other instanceof CanonicalForm form && compareTo(form) == 0;
    }

    @Override
    public int hashCode()
    {
        // the invariants themselves, not their table positions
        int hash = Arrays.hashCode(parityByRank);
        for (int rank = 0; rank < invariantByRank.length; rank++)
        {
            hash = 31 * hash + invariantAt(rank).hashCode();
        }
        return 31 * (31 * hash + Arrays.hashCode(keyOffset)) + Arrays.hashCode(keys);
    }

    /** Compares the bond keys of the atoms at a rank, the atom with fewer bonds first. */
    private int compareKeys(CanonicalForm other, int rank)
    {
        int ours = keyOffset[rank + 1] - keyOffset[rank];
        int theirs = other.keyOffset[rank + 1] - other.keyOffset[rank];

        int limit = Math.min(ours, theirs);
        for (int index = 0; index < limit; index++)
        {
            int byKey = Long.compare(keys[keyOffset[rank] + index], other.keys[other.keyOffset[rank] + index]);
            if (byKey != 0)
            {
                return byKey;
            }
        }

        return Integer.compare(ours, theirs);
    }
}
