package com.ruben.chemistry.query;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.DoubleBondStereo;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.core.NeighbourReference;
import com.ruben.chemistry.util.IdentityMap;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finds occurrences of a {@link Query} as a substructure of a {@link Molecule}. */
public final class SubstructureMatcher
{
    private final Molecule molecule;

    public SubstructureMatcher(Molecule molecule)
    {
        this.molecule = molecule;
    }

    /** Every way {@code query} maps onto the molecule; empty if {@code query} has no atoms. */
    public List<Match> findMatches(Query query)
    {
        List<Match> matches = new ArrayList<>();
        if (query.atomCount() > 0)
        {
            search(query, new IdentityHashMap<>(), new IdentityHashMap<>(), matches, false, QuerySymmetry.NONE);
        }
        return matches;
    }

    /**
     * Like {@link #findMatches(Query)}, but with {@code queryAtom} bound to {@code anchor}.
     *
     * @throws IllegalArgumentException if {@code queryAtom} is not part of {@code query}
     */
    public List<Match> findMatches(Query query, QueryAtom queryAtom, Atom anchor)
    {
        List<Match> matches = new ArrayList<>();
        searchFrom(query, queryAtom, anchor, matches, false);
        return matches;
    }

    /**
     * Runs a search with {@code queryAtom} bound to {@code anchor}.
     *
     * @param firstOnly whether to stop at the first match
     * @return {@code true} if a match was found
     * @throws IllegalArgumentException if {@code queryAtom} is not part of {@code query}
     */
    private boolean searchFrom(Query query, QueryAtom queryAtom, Atom anchor, List<Match> matches, boolean firstOnly)
    {
        // bondsOf validates that queryAtom is part of query
        query.bondsOf(queryAtom);

        // the anchor must satisfy the position's predicate
        if (!queryAtom.predicate().matches(molecule, anchor))
        {
            return false;
        }

        // seed the maps so the search starts from the anchor
        Map<QueryAtom, Atom> assignment = new IdentityHashMap<>();
        Map<Atom, QueryAtom> reverse = new IdentityHashMap<>();
        assignment.put(queryAtom, anchor);
        reverse.put(anchor, queryAtom);

        if (!satisfiesStereoConstraints(query, queryAtom, assignment))
        {
            return false;
        }
        return search(query, assignment, reverse, matches, firstOnly, QuerySymmetry.NONE);
    }

    /**
     * Whether some match exists with {@code queryAtom} bound to {@code anchor}.
     *
     * @throws IllegalArgumentException if {@code queryAtom} is not part of {@code query}
     */
    public boolean matches(Query query, QueryAtom queryAtom, Atom anchor)
    {
        // only need one match
        return searchFrom(query, queryAtom, anchor, new ArrayList<>(1), true);
    }

    /** Like {@link #findMatches(Query)}, but with one representative match per distinct real substructure. */
    public List<Match> findDistinctMatches(Query query)
    {
        List<Match> matches = new ArrayList<>();
        if (query.atomCount() > 0)
        {
            search(query, new IdentityHashMap<>(), new IdentityHashMap<>(), matches, false, QuerySymmetry.of(query, molecule));
        }

        List<Match> distinct = new ArrayList<>();
        Set<Set<Atom>> seenAtomSets = new HashSet<>();
        for (Match match : matches)
        {
            if (seenAtomSets.add(match.atoms()))
            {
                distinct.add(match);
            }
        }
        return distinct;
    }

    public boolean matches(Query query)
    {
        if (query.atomCount() == 0)
        {
            return false;
        }
        return search(query, new IdentityHashMap<>(), new IdentityHashMap<>(), new ArrayList<>(1), true, QuerySymmetry.NONE);
    }

    /**
     * Extends {@code assignment} by one query atom in every way the molecule allows, collecting complete assignments.
     *
     * @param reverse {@code assignment} inverted
     * @param firstOnly whether to unwind at the first match
     * @return {@code true} if the search should stop
     */
    private boolean search(
            Query query,
            Map<QueryAtom, Atom> assignment,
            Map<Atom, QueryAtom> reverse,
            List<Match> matches,
            boolean firstOnly,
            QuerySymmetry symmetry)
    {
        if (assignment.size() == query.atomCount())
        {
            // stereo requirements were checked as the placement deciding each was made
            matches.add(new Match(IdentityMap.copyOf(assignment), molecule));
            return firstOnly;
        }

        // place the most constrained query atom next, trying only plausible real atoms
        QueryAtom next = nextQueryAtom(query, assignment);
        for (Atom candidate : candidateAtoms(query, next, assignment))
        {
            // reject a used candidate, a failed predicate or a broken bond to a mapped neighbour
            if (reverse.containsKey(candidate)
                || !next.predicate().matches(molecule, candidate)
                || !bondsConsistent(query, next, candidate, assignment))
            {
                continue;
            }

            // extend the assignment and recurse
            assignment.put(next, candidate);
            reverse.put(candidate, next);
            symmetry.bind(next, candidate);

            // stop only when a match was found and firstOnly is set
            boolean stop = satisfiesStereoConstraints(query, next, assignment)
                && symmetry.comesFirst()
                && search(query, assignment, reverse, matches, firstOnly, symmetry);

            // backtrack
            assignment.remove(next);
            reverse.remove(candidate);
            symmetry.unbind(next);

            if (stop)
            {
                return true;
            }
        }
        return false;
    }

    /** The unmapped query atom with the most bonds to mapped atoms. */
    private static QueryAtom nextQueryAtom(Query query, Map<QueryAtom, Atom> assignment)
    {
        QueryAtom best = null;
        long bestMappedNeighbours = -1;
        for (QueryAtom atom : query.atoms())
        {
            if (assignment.containsKey(atom))
            {
                // already placed
                continue;
            }

            // bonds already leading to a mapped atom
            long mappedNeighbours = query.bondsOf(atom).stream().filter(bond -> assignment.containsKey(bond.getOther(atom))).count();

            // keep the most constrained atom
            if (mappedNeighbours > bestMappedNeighbours)
            {
                best = atom;
                bestMappedNeighbours = mappedNeighbours;
            }
        }
        if (best == null)
        {
            // callers guarantee an unmapped atom remains
            throw new IllegalStateException("No unmapped query atom remains");
        }
        return best;
    }

    /** The real atoms to try {@code queryAtom} against. */
    private List<Atom> candidateAtoms(Query query, QueryAtom queryAtom, Map<QueryAtom, Atom> assignment)
    {
        for (QueryBond queryBond : query.bondsOf(queryAtom))
        {
            // the real atom must be bonded to that neighbour's mapped atom
            Atom mappedNeighbour = assignment.get(queryBond.getOther(queryAtom));
            if (mappedNeighbour != null)
            {
                return molecule.bondsOf(mappedNeighbour).stream().map(realBond -> realBond.getOther(mappedNeighbour)).toList();
            }
        }

        // no mapped neighbour to narrow the search
        return molecule.atoms();
    }

    /** Whether every bond to a mapped neighbour has a real bond satisfying its predicate. */
    private boolean bondsConsistent(Query query, QueryAtom queryAtom, Atom candidate, Map<QueryAtom, Atom> assignment)
    {
        for (QueryBond queryBond : query.bondsOf(queryAtom))
        {
            Atom mappedNeighbour = assignment.get(queryBond.getOther(queryAtom));
            if (mappedNeighbour == null)
            {
                continue;
            }

            Bond realBond = molecule.bondBetween(candidate, mappedNeighbour).orElse(null);
            if (realBond == null || !queryBond.predicate().matches(molecule, realBond))
            {
                return false;
            }
        }
        return true;
    }

    /** Checks the stereo requirements decided by binding {@code placed}, as {@link QueryStereo} describes. */
    private boolean satisfiesStereoConstraints(Query query, QueryAtom placed, Map<QueryAtom, Atom> assignment)
    {
        for (QueryStereo.Constraint constraint : query.stereo().reading(placed))
        {
            if (!constraint.isDecidable(assignment))
            {
                continue;
            }

            // reproject the real stereochemistry onto the mapped atoms, as Molecule#chiralityOf does
            boolean satisfied = switch (constraint)
            {
                case QueryStereo.ChiralityConstraint chirality ->
                    chiralityMatches(query, chirality.stereocentre(), assignment, chirality.declared());
                case QueryStereo.DoubleBondConstraint doubleBond ->
                    doubleBondStereoMatches(query, doubleBond.stereoBond(), assignment, doubleBond.declared());
            };
            if (!satisfied)
            {
                return false;
            }
        }
        return true;
    }

    /** Whether the atom mapped to {@code queryAtom} has the declared chirality. */
    private boolean chiralityMatches(Query query, QueryAtom queryAtom, Map<QueryAtom, Atom> assignment, Query.DeclaredChirality declared)
    {
        Atom realAtom = assignment.get(queryAtom);

        // an implicit hydrogen in the pattern only fits an atom that has one, and vice versa
        boolean includesImplicitHydrogen = declared.includesImplicitHydrogen();
        if (includesImplicitHydrogen != (realAtom.hydrogenCount().orElse(0) > 0))
        {
            return false;
        }

        // the real neighbour order matching the query's, implicit hydrogen first
        List<NeighbourReference> realOrder = new ArrayList<>();
        if (includesImplicitHydrogen)
        {
            realOrder.add(Molecule.IMPLICIT_HYDROGEN);
        }
        query.bondsOf(queryAtom).stream()
            .<NeighbourReference>map(queryBond -> molecule.bondBetween(realAtom, assignment.get(queryBond.getOther(queryAtom))).orElseThrow())
            .forEach(realOrder::add);

        // the query must list every neighbour the real atom has
        if (realOrder.size() != realNeighbourCount(realAtom))
        {
            return false;
        }
        return molecule.chiralityOf(realAtom, realOrder).filter(actual -> actual == declared.chirality()).isPresent();
    }

    /** The neighbour count chirality is stored against: implicit hydrogen, if any, plus real bonds. */
    private int realNeighbourCount(Atom atom)
    {
        return (atom.hydrogenCount().orElse(0) > 0 ? 1 : 0) + molecule.bondsOf(atom).size();
    }

    /** Whether the bond mapped to {@code queryBond} has the required stereo configuration. */
    private boolean doubleBondStereoMatches(Query query, QueryBond queryBond, Map<QueryAtom, Atom> assignment, DoubleBondStereo required)
    {
        QueryAtom queryFirst = queryBond.first();
        QueryAtom querySecond = queryBond.second();
        Atom realFirst = assignment.get(queryFirst);
        Atom realSecond = assignment.get(querySecond);

        // each endpoint needs a reference substituent
        Bond queryFirstSideReference = defaultReferenceBond(query, queryBond, queryFirst, assignment);
        Bond querySecondSideReference = defaultReferenceBond(query, queryBond, querySecond, assignment);
        if (queryFirstSideReference == null || querySecondSideReference == null)
        {
            return false;
        }

        Bond realBond = molecule.bondBetween(realFirst, realSecond).orElseThrow();

        // Molecule.doubleBondStereoOf takes references in order of realBond's first() and second()
        boolean queryFirstIsRealFirst = realBond.first() == realFirst;
        Bond realBondFirstReference = queryFirstIsRealFirst ? queryFirstSideReference : querySecondSideReference;
        Bond realBondSecondReference = queryFirstIsRealFirst ? querySecondSideReference : queryFirstSideReference;

        return molecule.doubleBondStereoOf(realBond, realBondFirstReference, realBondSecondReference).filter(actual -> actual == required).isPresent();
    }

    /** The real bond for {@code queryAtom}'s default reference substituent, or {@code null} if it has none. */
    private Bond defaultReferenceBond(Query query, QueryBond queryBond, QueryAtom queryAtom, Map<QueryAtom, Atom> assignment)
    {
        QueryBond reference = query.referenceBondOf(queryBond, queryAtom).orElse(null);
        if (reference == null)
        {
            return null;
        }

        Atom realAtom = assignment.get(queryAtom);
        Atom realNeighbour = assignment.get(reference.getOther(queryAtom));
        return molecule.bondBetween(realAtom, realNeighbour).orElseThrow();
    }
}
