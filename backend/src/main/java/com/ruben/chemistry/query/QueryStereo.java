package com.ruben.chemistry.query;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.DoubleBondStereo;
import com.ruben.chemistry.util.IdentityMap;
import com.ruben.chemistry.util.IdentitySet;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The stereochemistry requirements a {@link Query} declares.
 * A chirality reads its stereocentre and every neighbour position; a double bond stereo reads both
 * endpoints and each endpoint's reference substituent.
 */
final class QueryStereo
{
    /** Each requirement, held against every position it reads, by reference identity. */
    private final Map<QueryAtom, List<Constraint>> byDependency;

    private QueryStereo(Map<QueryAtom, List<Constraint>> byDependency)
    {
        this.byDependency = byDependency;
    }

    /** Indexes the requirements {@code query} declares by the positions they read. */
    static QueryStereo of(Query query)
    {
        List<Constraint> constraints = new ArrayList<>();
        query.declaredChirality().forEach((stereocentre, declared) ->
            constraints.add(new ChiralityConstraint(stereocentre, declared, chiralityDependencies(query, stereocentre))));
        query.declaredDoubleBondStereo().forEach((stereoBond, declared) ->
            constraints.add(new DoubleBondConstraint(stereoBond, declared, doubleBondDependencies(query, stereoBond))));

        Map<QueryAtom, List<Constraint>> byDependency = new IdentityHashMap<>();
        for (Constraint constraint : constraints)
        {
            for (QueryAtom dependency : constraint.dependencies())
            {
                byDependency.computeIfAbsent(dependency, position -> new ArrayList<>()).add(constraint);
            }
        }
        return new QueryStereo(IdentityMap.copyOf(byDependency));
    }

    /** The requirements whose verdict reads {@code position}, by reference identity. */
    List<Constraint> reading(QueryAtom position)
    {
        // explicit null check avoids getOrDefault probing the map twice on a miss
        List<Constraint> constraints = byDependency.get(position);
        return constraints == null ? List.of() : constraints;
    }

    private static List<QueryAtom> chiralityDependencies(Query query, QueryAtom stereocentre)
    {
        Set<QueryAtom> dependencies = IdentitySet.of();
        dependencies.add(stereocentre);
        for (QueryBond bond : query.bondsOf(stereocentre))
        {
            dependencies.add(bond.getOther(stereocentre));
        }
        return List.copyOf(dependencies);
    }

    private static List<QueryAtom> doubleBondDependencies(Query query, QueryBond stereoBond)
    {
        Set<QueryAtom> dependencies = IdentitySet.of();
        for (QueryAtom endpoint : List.of(stereoBond.first(), stereoBond.second()))
        {
            dependencies.add(endpoint);
            // a missing reference makes the requirement unsatisfiable, which both endpoints already settle
            query.referenceBondOf(stereoBond, endpoint).ifPresent(reference -> dependencies.add(reference.getOther(endpoint)));
        }
        return List.copyOf(dependencies);
    }

    /** One declared stereochemistry requirement. */
    sealed interface Constraint
    {
        /** The atom positions this requirement reads, by reference identity. */
        List<QueryAtom> dependencies();

        /** Whether every position this requirement reads is mapped. */
        default boolean isDecidable(Map<QueryAtom, Atom> assignment)
        {
            if (assignment.size() < dependencies().size())
            {
                return false;
            }

            for (QueryAtom dependency : dependencies())
            {
                if (!assignment.containsKey(dependency))
                {
                    return false;
                }
            }
            return true;
        }
    }

    record ChiralityConstraint(QueryAtom stereocentre, Query.DeclaredChirality declared, List<QueryAtom> dependencies) implements Constraint
    {
    }

    record DoubleBondConstraint(QueryBond stereoBond, DoubleBondStereo declared, List<QueryAtom> dependencies) implements Constraint
    {
    }
}
