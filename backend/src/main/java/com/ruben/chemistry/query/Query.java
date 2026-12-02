package com.ruben.chemistry.query;

import com.ruben.chemistry.core.Chirality;
import com.ruben.chemistry.core.DoubleBondStereo;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.smarts.SmartsParser;
import com.ruben.chemistry.util.CachedFunction;
import com.ruben.chemistry.util.CachedValue;
import com.ruben.chemistry.util.IdentityMap;
import com.ruben.chemistry.util.IdentitySet;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/** A SMARTS substructure pattern: {@link QueryAtom} positions connected by {@link QueryBond}s. */
public final class Query implements MatchingQuery
{
    private final List<QueryAtom> atoms;
    private final List<QueryBond> bonds;
    private final Supplier<Map<QueryAtom, List<QueryBond>>> incidentBonds;
    private final Function<QueryAtom, Map<QueryAtom, QueryBond>> bondsByNeighbour = CachedFunction.byIdentity(this::buildBondsByNeighbour);
    private final Map<QueryAtom, DeclaredChirality> chiralityByAtom;
    private final Map<QueryBond, DoubleBondStereo> doubleBondStereoByBond;
    private final Supplier<QueryStereo> stereo = new CachedValue<>(() -> QueryStereo.of(this));

    /**
     * Reads a query written in SMARTS.
     *
     * @throws com.ruben.chemistry.notation.InvalidNotationException if the pattern is not valid SMARTS
     */
    public static Query fromSmarts(String smarts)
    {
        return new SmartsParser(smarts).parseQuery();
    }

    /** Chirality and double bond stereo maps are keyed by reference identity. */
    Query(List<QueryAtom> atoms, List<QueryBond> bonds, Map<QueryAtom, DeclaredChirality> chirality, Map<QueryBond, DoubleBondStereo> doubleBondStereo)
    {
        this.atoms = List.copyOf(atoms);
        this.bonds = List.copyOf(bonds);
        this.incidentBonds = new CachedValue<>(() -> buildIncidentBonds(this.atoms, this.bonds));
        this.chiralityByAtom = IdentityMap.copyOf(chirality);
        this.doubleBondStereoByBond = IdentityMap.copyOf(doubleBondStereo);
    }

    @Override
    public List<Match> findMatches(Molecule molecule)
    {
        return new SubstructureMatcher(molecule).findMatches(this);
    }

    /** Stops at the first match rather than enumerating every one. */
    @Override
    public boolean matches(Molecule molecule)
    {
        return new SubstructureMatcher(molecule).matches(this);
    }

    public List<QueryAtom> atoms()
    {
        return atoms;
    }

    public List<QueryBond> bonds()
    {
        return bonds;
    }

    public int atomCount()
    {
        return atoms.size();
    }

    /** The first atom position, which a recursive sub-pattern binds to its tested atom; empty if there is none. */
    public Optional<QueryAtom> anchorAtom()
    {
        return atoms.isEmpty() ? Optional.empty() : Optional.of(atoms.getFirst());
    }

    /**
     * The bond positions incident to {@code atom}, in no particular order.
     *
     * @throws IllegalArgumentException if {@code atom} is not part of this query
     */
    public List<QueryBond> bondsOf(QueryAtom atom)
    {
        List<QueryBond> result = incidentBonds.get().get(atom);
        if (result == null)
        {
            throw new IllegalArgumentException("Query atom is not part of this query: " + atom);
        }
        return result;
    }

    /**
     * The bond position between two atom positions, or empty if they aren't directly bonded.
     *
     * @throws IllegalArgumentException if {@code first} is not part of this query
     */
    public Optional<QueryBond> bondBetween(QueryAtom first, QueryAtom second)
    {
        return Optional.ofNullable(bondsByNeighbour.apply(first).get(second));
    }

    private Map<QueryAtom, QueryBond> buildBondsByNeighbour(QueryAtom atom)
    {
        Map<QueryAtom, QueryBond> byNeighbour = new IdentityHashMap<>();
        for (QueryBond bond : bondsOf(atom))
        {
            // a repeated pair keeps the first bond, as a scan of bondsOf would
            byNeighbour.putIfAbsent(bond.getOther(atom), bond);
        }
        return byNeighbour;
    }

    /**
     * The declared chirality of a query atom, if any.
     *
     * @throws IllegalArgumentException if {@code atom} is not part of this query
     */
    public Optional<Chirality> chiralityOf(QueryAtom atom)
    {
        requireAtom(atom);
        return Optional.ofNullable(chiralityByAtom.get(atom)).map(DeclaredChirality::chirality);
    }

    /**
     * Whether the declared chirality counts an implicit hydrogen among the neighbours.
     *
     * @throws IllegalArgumentException if {@code atom} is not part of this query
     */
    public boolean chiralityIncludesImplicitHydrogen(QueryAtom atom)
    {
        requireAtom(atom);
        DeclaredChirality declared = chiralityByAtom.get(atom);
        return declared != null && declared.includesImplicitHydrogen();
    }

    private void requireAtom(QueryAtom atom)
    {
        if (!incidentBonds.get().containsKey(atom))
        {
            throw new IllegalArgumentException("Query atom is not part of this query: " + atom);
        }
    }

    /** Declared chirality of the stereocentres only, keyed by atom identity. */
    Map<QueryAtom, DeclaredChirality> declaredChirality()
    {
        return chiralityByAtom;
    }

    /** Declared configuration of the stereo bonds only, relative to the references of {@link #doubleBondStereoOf}. */
    Map<QueryBond, DoubleBondStereo> declaredDoubleBondStereo()
    {
        return doubleBondStereoByBond;
    }

    QueryStereo stereo()
    {
        return stereo.get();
    }

    /** @param includesImplicitHydrogen whether an implicit hydrogen is the first of the neighbours */
    record DeclaredChirality(Chirality chirality, boolean includesImplicitHydrogen)
    {
    }

    /**
     * The declared stereo configuration of a query bond, relative to each endpoint's default
     * reference substituent (the first other bond in {@link #bondsOf} order); empty if none.
     *
     * @throws IllegalArgumentException if {@code bond} is not part of this query
     */
    public Optional<DoubleBondStereo> doubleBondStereoOf(QueryBond bond)
    {
        requireBond(bond);
        return Optional.ofNullable(doubleBondStereoByBond.get(bond));
    }

    /**
     * The bond to {@code endpoint}'s default reference substituent: its first bond other than
     * {@code bond}, or empty if it has none.
     *
     * @throws IllegalArgumentException if {@code endpoint} is not part of this query
     */
    Optional<QueryBond> referenceBondOf(QueryBond bond, QueryAtom endpoint)
    {
        for (QueryBond candidate : bondsOf(endpoint))
        {
            if (candidate != bond)
            {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    private void requireBond(QueryBond bond)
    {
        if (bonds.stream().noneMatch(candidate -> candidate == bond))
        {
            throw new IllegalArgumentException("Query bond is not part of this query: " + bond);
        }
    }

    private static Map<QueryAtom, List<QueryBond>> buildIncidentBonds(List<QueryAtom> atoms, List<QueryBond> bonds)
    {
        Map<QueryAtom, List<QueryBond>> adjacency = new IdentityHashMap<>();
        for (QueryAtom atom : atoms)
        {
            adjacency.put(atom, new ArrayList<>());
        }

        for (QueryBond bond : bonds)
        {
            adjacency.get(bond.first()).add(bond);
            adjacency.get(bond.second()).add(bond);
        }

        Map<QueryAtom, List<QueryBond>> immutable = new IdentityHashMap<>();
        for (Map.Entry<QueryAtom, List<QueryBond>> entry : adjacency.entrySet())
        {
            immutable.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return Collections.unmodifiableMap(immutable);
    }

    public static final class Builder
    {
        private final List<QueryAtom> atoms = new ArrayList<>();
        private final List<QueryBond> bonds = new ArrayList<>();
        private final Set<QueryAtom> added = IdentitySet.of();
        private final Map<QueryAtom, DeclaredChirality> chirality = new IdentityHashMap<>();
        private final Map<QueryBond, DoubleBondStereo> doubleBondStereo = new IdentityHashMap<>();

        public Builder addAtom(QueryAtom atom)
        {
            added.add(atom);
            atoms.add(atom);
            return this;
        }

        public Builder addAtoms(QueryAtom... atoms)
        {
            for (QueryAtom atom : atoms)
            {
                addAtom(atom);
            }
            return this;
        }

        /**
         * Adds a bond between two previously added atom positions.
         *
         * @throws IllegalArgumentException if either atom was not added via {@link #addAtom}
         */
        public Builder addBond(QueryAtom first, QueryAtom second, BondPredicate predicate)
        {
            requireAdded(first);
            requireAdded(second);
            bonds.add(new QueryBond(first, second, predicate));
            return this;
        }

        /**
         * Declares an atom position as a stereocentre.
         *
         * @param chirality the declared chirality, or {@code null} to remove it
         * @throws IllegalArgumentException if {@code atom} was not added via {@link #addAtom}
         */
        public Builder setChirality(QueryAtom atom, Chirality chirality)
        {
            return setChirality(atom, chirality, false);
        }

        /**
         * Declares a stereocentre whose neighbours include an implicit hydrogen held first, as {@code [C@H]} writes.
         *
         * @param chirality the declared chirality, or {@code null} to remove it
         * @throws IllegalArgumentException if {@code atom} was not added via {@link #addAtom}
         */
        public Builder setChirality(QueryAtom atom, Chirality chirality, boolean includesImplicitHydrogen)
        {
            requireAdded(atom);
            if (chirality == null)
            {
                this.chirality.remove(atom);
            }
            else
            {
                this.chirality.put(atom, new DeclaredChirality(chirality, includesImplicitHydrogen));
            }
            return this;
        }

        /**
         * Declares the stereo configuration of a bond, relative to the default reference substituents of {@link Query#doubleBondStereoOf(QueryBond)}.
         *
         * @param stereo the declared configuration, or {@code null} to remove it
         * @throws IllegalArgumentException if no bond exists between {@code first} and {@code second}
         */
        public Builder setDoubleBondStereo(QueryAtom first, QueryAtom second, DoubleBondStereo stereo)
        {
            QueryBond bond = findBond(first, second);
            if (bond == null)
            {
                throw new IllegalArgumentException("No bond exists between the given atoms");
            }
            if (stereo == null)
            {
                doubleBondStereo.remove(bond);
            }
            else
            {
                doubleBondStereo.put(bond, stereo);
            }
            return this;
        }

        public Query build()
        {
            return new Query(atoms, bonds, chirality, doubleBondStereo);
        }

        private QueryBond findBond(QueryAtom first, QueryAtom second)
        {
            return bonds.stream().filter(bond -> bond.matches(first, second)).findFirst().orElse(null);
        }

        private void requireAdded(QueryAtom atom)
        {
            if (!added.contains(atom))
            {
                throw new IllegalArgumentException("Query atom was not added to this builder: " + atom);
            }
        }
    }
}
