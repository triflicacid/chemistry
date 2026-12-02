package com.ruben.chemistry.query;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.util.PermutationSearch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Symmetries of a query relative to a target molecule.
 * Two positions are interchangeable when swapping them preserves their degrees, accepted atoms and accepted bonds.
 * Queries declaring chirality or double-bond stereo are not supported.
 */
final class QuerySymmetry
{
    private static final int UNBOUND = -1;

    /** Used for a query with no usable symmetry, where every mapping is explored. */
    static final QuerySymmetry NONE = new QuerySymmetry(List.of(), Map.of(), Map.of());

    /** Caps the work spent on a highly symmetric query; a subset of the symmetries still prunes soundly. */
    private static final int MAX_PERMUTATIONS = 64;

    /** The non-identity symmetries, mapping each position index to its permuted position index. */
    private final List<int[]> permutations;

    /** Maps each query atom to its index in the list returned by {@link Query#atoms()}. */
    private final Map<QueryAtom, Integer> positionIndices;

    /** Maps each molecule atom to its index in the molecule's atom ordering. */
    private final Map<Atom, Integer> moleculeIndices;

    /** The real atom bound to each position, by molecule atom index, or {@link #UNBOUND}. */
    private final int[] boundTo;

    private QuerySymmetry(List<int[]> permutations, Map<QueryAtom, Integer> positionIndices, Map<Atom, Integer> moleculeIndices)
    {
        this.permutations = permutations;
        this.positionIndices = positionIndices;
        this.moleculeIndices = moleculeIndices;
        this.boundTo = new int[positionIndices.size()];
        Arrays.fill(this.boundTo, UNBOUND);
    }

    /** The symmetries valid for {@code molecule}, or {@link #NONE} when the query is unsupported. */
    static QuerySymmetry of(Query query, Molecule molecule)
    {
        // stereochemistry is unsupported
        if (!query.declaredChirality().isEmpty() || !query.declaredDoubleBondStereo().isEmpty())
        {
            return NONE;
        }

        // a lone position can only map to itself
        List<QueryAtom> positions = query.atoms();
        if (positions.size() < 2)
        {
            return NONE;
        }

        List<int[]> permutations = permutationsOf(query, molecule, positions);
        if (permutations.isEmpty())
        {
            return NONE;
        }
        return new QuerySymmetry(permutations, indexBy(positions), indexBy(molecule.atoms()));
    }

    /** Every non-identity permutation of {@code positions} that preserves the query. */
    private static List<int[]> permutationsOf(Query query, Molecule molecule, List<QueryAtom> positions)
    {
        int size = positions.size();

        int[] degrees = degreesOf(query, positions);
        List<BitSet> acceptedAtoms = acceptedAtomsOf(molecule, positions);
        QueryBond[][] joining = joiningBonds(query, positions);
        Map<QueryBond, BitSet> acceptedBonds = acceptedBondsOf(molecule, query);

        List<int[]> candidates = PermutationSearch.find(
                size,
                MAX_PERMUTATIONS + 1,
                (permutation, position, target) ->
                        degrees[position] == degrees[target]
                                && acceptedAtoms.get(position).equals(acceptedAtoms.get(target))
                                && bondsAgree(permutation, position, target, joining, acceptedBonds));

        return candidates.stream()
                .filter(permutation -> !isIdentity(permutation))
                .limit(MAX_PERMUTATIONS)
                .toList();
    }

    private static boolean isIdentity(int[] permutation)
    {
        for (int i = 0; i < permutation.length; i++)
        {
            if (permutation[i] != i)
            {
                return false;
            }
        }
        return true;
    }

    /** The bond count of each position, by position index. */
    private static int[] degreesOf(Query query, List<QueryAtom> positions)
    {
        int[] degrees = new int[positions.size()];
        for (int i = 0; i < positions.size(); i++)
        {
            degrees[i] = query.bondsOf(positions.get(i)).size();
        }
        return degrees;
    }

    /** The real atoms each position accepts, by position index. */
    private static List<BitSet> acceptedAtomsOf(Molecule molecule, List<QueryAtom> positions)
    {
        List<BitSet> acceptedAtoms = new ArrayList<>(positions.size());
        for (QueryAtom position : positions)
        {
            acceptedAtoms.add(accepted(molecule, position));
        }
        return acceptedAtoms;
    }

    /** The query bond joining each pair of position indices, symmetric, or {@code null} where unbonded. */
    private static QueryBond[][] joiningBonds(Query query, List<QueryAtom> positions)
    {
        int size = positions.size();
        QueryBond[][] joining = new QueryBond[size][size];
        for (int i = 0; i < size; i++)
        {
            for (int j = i + 1; j < size; j++)
            {
                QueryBond bond = query.bondBetween(positions.get(i), positions.get(j)).orElse(null);
                joining[i][j] = bond;
                joining[j][i] = bond;
            }
        }
        return joining;
    }

    /** The real bonds each query bond accepts, keyed by bond identity. */
    private static Map<QueryBond, BitSet> acceptedBondsOf(Molecule molecule, Query query)
    {
        Map<QueryBond, BitSet> acceptedBonds = new IdentityHashMap<>();
        for (QueryBond bond : query.bonds())
        {
            acceptedBonds.put(bond, accepted(molecule, bond));
        }
        return acceptedBonds;
    }

    /** Maps each item, by identity, to its index in the list. */
    private static <T> Map<T, Integer> indexBy(List<T> items)
    {
        Map<T, Integer> indices = new IdentityHashMap<>();
        for (int i = 0; i < items.size(); i++)
        {
            indices.put(items.get(i), i);
        }
        return indices;
    }

    /** The atoms of {@code molecule} that {@code position} accepts, by atom index. */
    private static BitSet accepted(Molecule molecule, QueryAtom position)
    {
        List<Atom> atoms = molecule.atoms();
        BitSet set = new BitSet(atoms.size());
        for (int i = 0; i < atoms.size(); i++)
        {
            if (position.predicate().matches(molecule, atoms.get(i)))
            {
                set.set(i);
            }
        }
        return set;
    }

    /** The bonds of {@code molecule} that {@code bond} accepts, by bond index. */
    private static BitSet accepted(Molecule molecule, QueryBond bond)
    {
        List<Bond> bonds = molecule.bonds();
        BitSet set = new BitSet(bonds.size());
        for (int i = 0; i < bonds.size(); i++)
        {
            if (bond.predicate().matches(molecule, bonds.get(i)))
            {
                set.set(i);
            }
        }
        return set;
    }

    /** Whether mapping {@code position} to {@code target} keeps every bond to an already-permuted position. */
    private static boolean bondsAgree(
            int[] permutation,
            int position,
            int target,
            QueryBond[][] joining,
            Map<QueryBond, BitSet> acceptedBonds)
    {
        // later positions test their pair with this one in their turn
        for (int earlier = 0; earlier < position; earlier++)
        {
            QueryBond before = joining[position][earlier];
            QueryBond after = joining[target][permutation[earlier]];
            // the mapped pair must be bonded exactly when this pair is
            if ((before == null) != (after == null))
            {
                return false;
            }
            if (before != null && !acceptedBonds.get(before).equals(acceptedBonds.get(after)))
            {
                return false;
            }
        }
        return true;
    }

    int symmetryCount()
    {
        return permutations.size();
    }

    /** Records that a position is bound to a real atom. */
    void bind(QueryAtom position, Atom atom)
    {
        Integer index = positionIndices.get(position);
        if (index != null)
        {
            boundTo[index] = moleculeIndices.get(atom);
        }
    }

    /** Undoes a {@link #bind}. */
    void unbind(QueryAtom position)
    {
        Integer index = positionIndices.get(position);
        if (index != null)
        {
            boundTo[index] = UNBOUND;
        }
    }

    /**
     * Whether the current binding is the first of its symmetric equivalents, so the search can continue below it.
     * For example {@code CC} against ethane keeps the order taking the first carbon first.
     */
    boolean comesFirst()
    {
        for (int[] permutation : permutations)
        {
            if (!comesFirstUnder(permutation))
            {
                return false;
            }
        }
        return true;
    }

    /** False only once the permutation gives an equivalent assignment that comes first. */
    private boolean comesFirstUnder(int[] permutation)
    {
        for (int i = 0; i < permutation.length; i++)
        {
            int mine = boundTo[i];
            int theirs = boundTo[permutation[i]];
            if (mine == UNBOUND || theirs == UNBOUND)
            {
                // nothing to compare yet
                return true;
            }
            // the first differing position decides, as a lexicographic comparison
            if (mine != theirs)
            {
                return mine < theirs;
            }
        }
        // the permutation maps the assignment onto itself
        return true;
    }
}
