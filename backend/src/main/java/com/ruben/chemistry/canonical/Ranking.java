package com.ruben.chemistry.canonical;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.util.CachedValue;
import com.ruben.chemistry.util.IdentityMap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Each atom's rank, as computed by a {@link Ranker}. */
public final class Ranking
{
    private final Map<Atom, Integer> rankByAtom;
    private final Supplier<List<Atom>> atomsByAscendingRank = new CachedValue<>(this::sortByAscendingRank);

    Ranking(Map<Atom, Integer> rankByAtom)
    {
        this.rankByAtom = IdentityMap.copyOf(rankByAtom);
    }

    /** Returns the atom's rank, looked up by reference identity. */
    public int rankOf(Atom atom)
    {
        Integer rank = rankByAtom.get(atom);
        if (rank == null)
        {
            throw new IllegalArgumentException("Atom was not part of the ranked molecule: " + atom);
        }
        return rank;
    }

    public int size()
    {
        return rankByAtom.size();
    }

    /** Returns the atoms by ascending rank, as an unmodifiable list. */
    public List<Atom> atomsByAscendingRank()
    {
        return atomsByAscendingRank.get();
    }

    private List<Atom> sortByAscendingRank()
    {
        List<Atom> atoms = new ArrayList<>(rankByAtom.keySet());
        atoms.sort(Comparator.comparingInt(this::rankOf));
        return List.copyOf(atoms);
    }

    /** Orders an atom's bonds by the rank of the atom each leads to, keeping ties in the order given. */
    public static List<Bond> bondsByAscendingRank(Ranking ranking, Atom atom, List<Bond> bonds)
    {
        if (bonds.size() < 2)
        {
            return bonds;
        }

        Bond[] ordered = bonds.toArray(new Bond[0]);
        int[] ranks = new int[ordered.length];
        for (int index = 0; index < ordered.length; index++)
        {
            ranks[index] = ranking.rankOf(ordered[index].getOther(atom));
        }

        for (int index = 1; index < ordered.length; index++)
        {
            Bond bond = ordered[index];
            int rank = ranks[index];

            int place = index;
            while (place > 0 && ranks[place - 1] > rank)
            {
                ordered[place] = ordered[place - 1];
                ranks[place] = ranks[place - 1];
                place--;
            }
            ordered[place] = bond;
            ranks[place] = rank;
        }
        return Arrays.asList(ordered);
    }
}
