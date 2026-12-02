package com.ruben.chemistry.core;

import com.ruben.chemistry.util.CachedFunction;
import com.ruben.chemistry.smiles.SmilesParser;
import com.ruben.chemistry.util.CachedValue;
import com.ruben.chemistry.util.IdentitySet;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * An immutable set of {@link Atom}s joined by {@link Bond}s, with any declared stereochemistry, built through {@link Builder}.
 * <p>
 * Atoms and bonds are identified by reference identity, not by {@link Atom#equals}.
 */
public final class Molecule
{
    /**
     * Stands in for an atom's implicit hydrogen where a {@link NeighbourReference} is expected.
     */
    public static final NeighbourReference IMPLICIT_HYDROGEN = ImplicitHydrogen.INSTANCE;

    /** Reads a molecule written in SMILES. */
    public static Molecule fromSmiles(String smiles)
    {
        return new SmilesParser(smiles).parse();
    }

    private final List<Atom> atoms;
    private final List<Bond> bonds;
    private final CachedValue<Map<Atom, List<Bond>>> incidentBonds;
    private final Function<Atom, Map<Atom, Bond>> bondsByNeighbour = CachedFunction.byIdentity(this::buildBondsByNeighbour);
    private final Function<Atom, Integer> implicitHydrogenCounts = CachedFunction.byIdentity(this::computeImplicitHydrogenCount);
    private final Function<Atom, Integer> valences = CachedFunction.byIdentity(this::computeValence);
    private final Function<Atom, Integer> ringCounts = CachedFunction.byIdentity(this::computeRingCount);
    private final Function<Atom, Set<Integer>> ringSizes = CachedFunction.byIdentity(this::computeRingSizes);
    private final Map<Atom, Chirality> chiralityByAtom;
    private final Map<Bond, DoubleBondStereo> doubleBondStereoByBond;
    private final CachedValue<Set<Bond>> ringBonds = new CachedValue<>(this::computeRingBonds);
    private final CachedValue<Set<Bond>> bridges = new CachedValue<>(this::computeBridges);
    private final CachedValue<Stereochemistry> stereochemistry = new CachedValue<>(() -> Stereochemistry.of(this));
    private final CachedValue<List<Molecule>> rings = new CachedValue<>(this::computeRings);
    private final CachedValue<List<PiSystem>> piSystems = new CachedValue<>(() -> PiSystem.of(this));
    private final CachedValue<Map<Atom, PiSystem>> piSystemByAtom = new CachedValue<>(this::buildPiSystemByAtom);
    private final Function<Molecule, RingAnalysis> ringAnalyses = CachedFunction.byIdentity(this::computeRingAnalysis);
    private final CachedValue<List<Molecule>> fragments = new CachedValue<>(() -> MoleculeFragmenter.fragment(this));
    private final CachedValue<CycleFinder.Cycles> cycles = new CachedValue<>(() -> CycleFinder.analyse(this));

    Molecule(List<Atom> atoms, List<Bond> bonds, Map<Atom, Chirality> chirality, Map<Bond, DoubleBondStereo> doubleBondStereo)
    {
        this.atoms = List.copyOf(atoms);
        this.bonds = List.copyOf(bonds);
        this.incidentBonds = new CachedValue<>(() -> buildIncidentBonds(this.atoms, this.bonds));
        this.chiralityByAtom = new IdentityHashMap<>(chirality);
        this.doubleBondStereoByBond = new IdentityHashMap<>(doubleBondStereo);
    }

    public List<Atom> atoms()
    {
        return atoms;
    }

    public List<Bond> bonds()
    {
        return bonds;
    }

    /** Returns an arbitrary atom, suitable as a traversal starting point. */
    public Optional<Atom> anyAtom()
    {
        return atoms.isEmpty() ? Optional.empty() : Optional.of(atoms.getFirst());
    }

    /** Counts the atoms, not including implicit hydrogen. */
    public int atomCount()
    {
        return atoms.size();
    }

    public int bondCount()
    {
        return bonds.size();
    }

    public boolean containsAtom(Atom atom)
    {
        return incidentBonds.get().containsKey(atom);
    }

    /** Returns the bonds incident to an atom, in no particular order. */
    public List<Bond> bondsOf(Atom atom)
    {
        List<Bond> result = incidentBonds.get().get(atom);
        if (result == null)
        {
            throw new IllegalArgumentException("Atom is not part of this molecule: " + atom);
        }
        return result;
    }

    /** Returns the bond between two atoms, or empty if they are not directly bonded. */
    public Optional<Bond> bondBetween(Atom first, Atom second)
    {
        return Optional.ofNullable(bondsByNeighbour.apply(first).get(second));
    }

    private Map<Atom, Bond> buildBondsByNeighbour(Atom atom)
    {
        Map<Atom, Bond> byNeighbour = new IdentityHashMap<>();
        for (Bond bond : bondsOf(atom))
        {
            // putIfAbsent so a repeated pair resolves to the same bond a scan of bondsOf would find
            byNeighbour.putIfAbsent(bond.getOther(atom), bond);
        }
        return byNeighbour;
    }

    /** Returns the hydrogens attached to an atom, explicit or inferred. */
    public int totalHydrogenCount(Atom atom)
    {
        requireAtom(atom);
        return atom.hydrogenCount().orElseGet(() -> implicitHydrogenCount(atom));
    }

    /**
     * Splits an atom's hydrogens by mass number.
     *
     * @return the count per mass number, ascending and unmodifiable
     * @throws IllegalStateException if the atom carries more labelled hydrogens than it has hydrogens
     */
    public Map<Integer, Integer> hydrogenIsotopeCounts(Atom atom)
    {
        int total = totalHydrogenCount(atom);
        int labelled = atom.labelledHydrogenCount();
        if (labelled > total)
        {
            throw new IllegalStateException("Atom has more labelled hydrogens (" + labelled + ") than its " + total + " hydrogens: " + atom);
        }

        Map<Integer, Integer> counts = new TreeMap<>(atom.hydrogenIsotopes());
        // remaining must be protium
        if (total > labelled)
        {
            counts.put(1, total - labelled);
        }
        return Collections.unmodifiableMap(counts);
    }

    /** Counts an atom's hydrogens that were inferred rather than written. */
    public int implicitHydrogenCount(Atom atom)
    {
        return implicitHydrogenCounts.apply(atom);
    }

    /** Returns the hydrogen count that would fill an atom's valence, or 0 if its element has no known valence. */
    public int hydrogensToFillValence(Atom atom)
    {
        requireAtom(atom);
        BondContribution bonding = bondContributionOf(atom);
        OptionalInt valence = Valences.toFill(atom.element(), bonding.explicitSum());
        if (valence.isEmpty())
        {
            return 0;
        }

        // the aromatic weighting only ever spends the valence already chosen above
        int remainingAfterExplicitBonds = valence.getAsInt() - bonding.explicitSum();
        return Math.max(0, remainingAfterExplicitBonds - bonding.aromaticContribution());
    }

    private int computeImplicitHydrogenCount(Atom atom)
    {
        requireAtom(atom);
        // a written count is not an inferred one, however much it may agree with what would be inferred
        return atom.hydrogenCount().isPresent() ? 0 : hydrogensToFillValence(atom);
    }

    /** Returns an atom's real bond orders plus its hydrogens. */
    public int valence(Atom atom)
    {
        return valences.apply(atom);
    }

    private int computeValence(Atom atom)
    {
        requireAtom(atom);
        BondContribution bonding = bondContributionOf(atom);
        return bonding.explicitSum() + bonding.aromaticContribution() + totalHydrogenCount(atom);
    }

    private void requireAtom(Atom atom)
    {
        if (!containsAtom(atom))
        {
            throw new IllegalArgumentException("Atom is not part of this molecule: " + atom);
        }
    }

    private BondContribution bondContributionOf(Atom atom)
    {
        int explicitBondSum = 0;
        int aromaticBondCount = 0;
        for (Bond bond : bondsOf(atom))
        {
            switch (bond.order())
            {
                case SINGLE -> explicitBondSum++;
                case DOUBLE -> explicitBondSum += 2;
                case TRIPLE -> explicitBondSum += 3;
                case QUADRUPLE -> explicitBondSum += 4;
                case AROMATIC -> aromaticBondCount++;
            }
        }
        return new BondContribution(explicitBondSum, aromaticBondCount);
    }

    private record BondContribution(int explicitSum, int aromaticCount)
    {
        int aromaticContribution()
        {
            return Math.round(1.5f * aromaticCount);
        }
    }

    /** Splits this molecule into its connected fragments, keeping their stereochemistry. */
    public List<Molecule> fragments()
    {
        return fragments.get();
    }

    public int fragmentCount()
    {
        return fragments.get().size();
    }

    /** Returns whether every atom is reachable from every other, which an empty molecule is not. */
    public boolean isConnected()
    {
        return fragmentCount() == 1;
    }

    /** Finds every bond that lies on some cycle. */
    public Set<Bond> ringBonds()
    {
        return ringBonds.get();
    }

    /** Finds every bridge, a bond whose removal disconnects its fragment, which is cheaper than {@link #ringBonds()} for ring-membership checks. */
    public Set<Bond> bridges()
    {
        return bridges.get();
    }

    /** One atom on the depth-first search stack of {@link #computeBridges}, with the bond it was reached by and its bonds still to try. */
    private record SearchFrame(Atom atom, Bond via, Iterator<Bond> remaining)
    {
    }

    /** Finds all bridges using Tarjan's low-link algorithm. */
    private Set<Bond> computeBridges()
    {
        // DFS visitation order
        Map<Atom, Integer> discovery = new IdentityHashMap<>();

        // lowest discovery time reachable from the atom's DFS subtree
        Map<Atom, Integer> low = new IdentityHashMap<>();

        Set<Bond> found = IdentitySet.of();
        Deque<SearchFrame> stack = new ArrayDeque<>();

        for (Atom root : atoms)
        {
            if (discovery.containsKey(root))
            {
                continue;
            }

            discovery.put(root, discovery.size());

            low.put(root, discovery.get(root));

            stack.push(new SearchFrame(root, null, bondsOf(root).iterator()));

            while (!stack.isEmpty())
            {
                SearchFrame frame = stack.peek();
                if (frame.remaining().hasNext())
                {
                    Bond bond = frame.remaining().next();

                    // the bond used to enter this atom is not an alternative route
                    if (bond == frame.via())
                    {
                        continue;
                    }

                    Atom next = bond.getOther(frame.atom);
                    if (discovery.containsKey(next))
                    {
                        // an already-visited neighbour is a back edge, so it offers an alternative route
                        low.merge(frame.atom(), discovery.get(next), Math::min);
                    }
                    else
                    {
                        discovery.put(next, discovery.size());
                        low.put(next, discovery.get(next));
                        stack.push(new SearchFrame(next, bond, bondsOf(next).iterator()));
                    }
                }
                else
                {
                    stack.pop();

                    if (!stack.isEmpty())
                    {
                        Atom parent = stack.peek().atom();

                        low.merge(parent, low.get(frame.atom()), Math::min);

                        // a child subtree that cannot reach the parent or above leaves the tree edge as the only link
                        if (low.get(frame.atom()) > discovery.get(parent))
                        {
                            found.add(frame.via());
                        }
                    }
                }
            }
        }

        return found;
    }


    /** Returns the bonds of the relevant cycles, which cover every non-bridge bond. */
    private Set<Bond> computeRingBonds()
    {
        Set<Bond> ringBonds = IdentitySet.of();
        cycles.get().relevant().forEach(cycle -> ringBonds.addAll(cycle.bonds()));
        return ringBonds;
    }

    /** Enumerates a minimal set of rings covering {@link #ringBonds()}, each as a sub-molecule. */
    public List<Molecule> rings()
    {
        return rings.get();
    }

    /** Finds the conjugated π systems, each a ring or a set of rings fused into one plane. */
    public List<PiSystem> piSystems()
    {
        return piSystems.get();
    }

    /** Finds the π system an atom belongs to, or empty if it is in none. */
    public Optional<PiSystem> piSystemOf(Atom atom)
    {
        return Optional.ofNullable(piSystemByAtom.get().get(atom));
    }

    private Map<Atom, PiSystem> buildPiSystemByAtom()
    {
        Map<Atom, PiSystem> byAtom = new IdentityHashMap<>();
        // putIfAbsent, so that an atom somehow reached by two systems keeps the first of them
        piSystems().forEach(system -> system.atoms().forEach(atom -> byAtom.putIfAbsent(atom, system)));
        return byAtom;
    }

    /** Analyses one of this molecule's own rings, as {@link #rings()} returned it. */
    public RingAnalysis ringAnalysisOf(Molecule ring)
    {
        return ringAnalyses.apply(ring);
    }

    private RingAnalysis computeRingAnalysis(Molecule ring)
    {
        return RingAnalysis.of(this, ring.atoms());
    }

    /** Counts the relevant cycles (those not a combination of strictly shorter ones) through an atom. */
    public int ringCount(Atom atom)
    {
        return ringCounts.apply(atom);
    }

    private int computeRingCount(Atom atom)
    {
        requireAtom(atom);
        return (int) cycles.get().relevant().stream().filter(cycle -> cycle.atoms().contains(atom)).count();
    }

    /** Finds the sizes of the relevant cycles through an atom, independent of atom order (see {@link #ringCount(Atom)}). */
    public Set<Integer> ringSizes(Atom atom)
    {
        return ringSizes.apply(atom);
    }

    private Set<Integer> computeRingSizes(Atom atom)
    {
        requireAtom(atom);
        return cycles.get().relevant().stream()
            .filter(cycle -> cycle.atoms().contains(atom))
            .map(cycle -> cycle.atoms().size())
            .collect(Collectors.toUnmodifiableSet());
    }

    private List<Molecule> computeRings()
    {
        return cycles.get().basis().stream().map(CycleFinder::toMolecule).toList();
    }

    /**
     * Returns the declared chirality of a stereocentre, or empty if the atom is not one.
     * <p>
     * The value is relative to bond-addition order, so it depends on how this molecule was built.
     */
    public Optional<Chirality> chiralityOf(Atom atom)
    {
        return chiralityOf(atom, declaredNeighbourOrder(atom));
    }

    /**
     * Returns the declared chirality of a stereocentre, reprojected onto a caller-supplied neighbour order.
     *
     * @throws IllegalStateException if {@code order} does not match the stored order in size
     */
    public Optional<Chirality> chiralityOf(Atom atom, List<NeighbourReference> order)
    {
        if (!containsAtom(atom))
        {
            throw new IllegalArgumentException("Atom is not part of this molecule: " + atom);
        }
        Chirality declared = chiralityByAtom.get(atom);
        if (declared == null)
        {
            return Optional.empty();
        }
        return Optional.of(isOddPermutation(declaredNeighbourOrder(atom), order) ? declared.flip() : declared);
    }

    /** Returns the declared stereochemistry, indexed as {@link #atoms()} is. */
    public Stereochemistry stereochemistry()
    {
        return stereochemistry.get();
    }

    /** Builds the neighbour order chirality is stored against: the implicit hydrogen, then {@link #bondsOf(Atom)} in insertion order. */
    List<NeighbourReference> declaredNeighbourOrder(Atom atom)
    {
        List<NeighbourReference> order = new ArrayList<>();
        if (hasImplicitHydrogenSlot(atom))
        {
            order.add(IMPLICIT_HYDROGEN);
        }
        order.addAll(bondsOf(atom));
        return order;
    }

    boolean hasImplicitHydrogenSlot(Atom atom)
    {
        return atom.hydrogenCount().orElse(0) > 0;
    }

    /**
     * Determines by counting inversions whether reordering {@code from} into {@code to} is an odd permutation.
     *
     * @throws IllegalStateException if the lists differ in size
     */
    private static boolean isOddPermutation(List<NeighbourReference> from, List<NeighbourReference> to)
    {
        if (from.size() != to.size())
        {
            throw new IllegalStateException("Stereocentre's declared neighbour count (" + from.size() + ") does not match its given neighbour count (" + to.size() + ")");
        }

        // numbers each `from` entry by its index in `to`
        Map<NeighbourReference, Integer> positionInTo = new IdentityHashMap<>();
        for (int i = 0; i < to.size(); i++)
        {
            positionInTo.put(to.get(i), i);
        }

        int[] permutation = new int[from.size()];
        for (int i = 0; i < from.size(); i++)
        {
            permutation[i] = positionInTo.get(from.get(i));
        }

        // a permutation's parity is the parity of its inversion count
        int inversions = 0;
        for (int i = 0; i < permutation.length; i++)
        {
            for (int j = i + 1; j < permutation.length; j++)
            {
                if (permutation[i] > permutation[j])
                {
                    inversions++;
                }
            }
        }
        return inversions % 2 != 0;
    }

    /**
     * Returns the declared stereo configuration of a double bond, or empty if it has none.
     * <p>
     * The value is relative to each endpoint's first other bond in {@link #bondsOf(Atom)} order,
     * or {@link #IMPLICIT_HYDROGEN} if the endpoint has none.
     */
    public Optional<DoubleBondStereo> doubleBondStereoOf(Bond bond)
    {
        return doubleBondStereoOf(bond, declaredReference(bond, bond.first()), declaredReference(bond, bond.second()));
    }

    /**
     * Returns the declared stereo configuration of a double bond, reprojected onto a caller-supplied reference substituent at each end.
     *
     * @throws IllegalArgumentException if either reference does not identify a substituent of its endpoint
     */
    public Optional<DoubleBondStereo> doubleBondStereoOf(Bond bond, NeighbourReference firstReference, NeighbourReference secondReference)
    {
        requireBond(bond);
        DoubleBondStereo declared = doubleBondStereoByBond.get(bond);
        if (declared == null)
        {
            return Optional.empty();
        }

        requireReference(bond, bond.first(), firstReference);
        requireReference(bond, bond.second(), secondReference);

        // swapping one end's reference flips cis/trans and swapping both flips it back
        boolean flipped = (firstReference != declaredReference(bond, bond.first())) ^ (secondReference != declaredReference(bond, bond.second()));
        return Optional.of(flipped ? declared.flip() : declared);
    }

    /** Finds the default reference substituent used to declare a double bond's stereo. */
    NeighbourReference declaredReference(Bond doubleBond, Atom atom)
    {
        for (Bond candidate : bondsOf(atom))
        {
            if (candidate != doubleBond)
            {
                return candidate;
            }
        }
        // no other bond, so the only substituent left to measure against is the hydrogen
        return IMPLICIT_HYDROGEN;
    }

    /** Checks that a reference substituent is one of {@code atom}'s other than {@code doubleBond} itself. */
    private void requireReference(Bond doubleBond, Atom atom, NeighbourReference reference)
    {
        // the implicit hydrogen is not a bond, so there is nothing to look up: any atom may have one
        if (reference instanceof ImplicitHydrogen)
        {
            return;
        }
        if (reference instanceof Bond referenceBond && referenceBond != doubleBond)
        {
            for (Bond candidate : bondsOf(atom))
            {
                if (candidate == referenceBond)
                {
                    return;
                }
            }
        }
        throw new IllegalArgumentException("Reference does not identify a substituent of " + atom + " other than " + doubleBond);
    }

    private void requireBond(Bond bond)
    {
        if (bonds.stream().noneMatch(candidate -> candidate == bond))
        {
            throw new IllegalArgumentException("Bond is not part of this molecule: " + bond);
        }
    }

    public List<Atom> neighboursOf(Atom atom)
    {
        return bondsOf(atom).stream().map(bond -> bond.getOther(atom)).toList();
    }

    /** Returns a builder pre-populated with this molecule's atoms and bonds, unaffected by later changes to the original. */
    public Builder toBuilder()
    {
        Builder builder = new Builder();
        atoms.forEach(builder::addAtom);
        bonds.forEach(builder::addBond);
        chiralityByAtom.forEach(builder::setChirality);
        doubleBondStereoByBond.forEach((bond, stereo) -> builder.setDoubleBondStereo(bond.first(), bond.second(), stereo));
        return builder;
    }

    /** Builds, for each atom, an identity-keyed, immutable list of its incident bonds. */
    private static Map<Atom, List<Bond>> buildIncidentBonds(List<Atom> atoms, List<Bond> bonds)
    {
        Map<Atom, List<Bond>> adjacency = new IdentityHashMap<>();
        for (Atom atom : atoms)
        {
            adjacency.put(atom, new ArrayList<>());
        }

        for (Bond bond : bonds)
        {
            adjacency.get(bond.first()).add(bond);
            adjacency.get(bond.second()).add(bond);
        }

        Map<Atom, List<Bond>> immutable = new IdentityHashMap<>();
        for (Map.Entry<Atom, List<Bond>> entry : adjacency.entrySet())
        {
            immutable.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return Collections.unmodifiableMap(immutable);
    }

    /** Builds a {@link Molecule} by adding atoms and bonding them, tracking atoms by reference identity rather than {@link Atom#equals}. */
    public static final class Builder
    {
        private final List<Atom> atoms = new ArrayList<>();
        private final List<Bond> bonds = new ArrayList<>();
        private final Set<Atom> added = IdentitySet.of();
        private final Map<Atom, Chirality> chirality = new IdentityHashMap<>();
        private final Map<Bond, DoubleBondStereo> doubleBondStereo = new IdentityHashMap<>();

        public Builder addAtom(Atom atom)
        {
            added.add(atom);
            atoms.add(atom);
            return this;
        }

        public Builder addAtoms(Atom... atoms)
        {
            for (Atom atom : atoms)
            {
                addAtom(atom);
            }
            return this;
        }

        /**
         * Adds a bond between two previously added atoms.
         *
         * @throws IllegalArgumentException if either atom was not added, or the atoms are already bonded
         */
        public Builder addBond(Atom first, Atom second, BondOrder order)
        {
            requireAdded(first);
            requireAdded(second);
            if (indexOfBond(first, second) != -1)
            {
                throw new IllegalArgumentException("A bond already exists between the given atoms");
            }
            bonds.add(new Bond(first, second, order));
            return this;
        }

        public Builder addBond(Bond bond)
        {
            return addBond(bond.first(), bond.second(), bond.order());
        }

        /**
         * Declares an atom's chirality relative to the neighbour order on {@link Molecule#chiralityOf(Atom)}.
         *
         * @param chirality the chirality, or {@code null} to remove it
         * @throws IllegalArgumentException if the atom was not added
         */
        public Builder setChirality(Atom atom, Chirality chirality)
        {
            requireAdded(atom);
            if (chirality == null)
            {
                this.chirality.remove(atom);
            }
            else
            {
                this.chirality.put(atom, chirality);
            }
            return this;
        }

        /**
         * Declares a double bond's stereo relative to the default reference on {@link Molecule#doubleBondStereoOf(Bond)}.
         *
         * @param stereo the configuration, or {@code null} to remove it
         * @throws IllegalArgumentException if the atoms are not joined by a double bond
         */
        public Builder setDoubleBondStereo(Atom first, Atom second, DoubleBondStereo stereo)
        {
            int index = indexOfBond(first, second);
            if (index == -1)
            {
                throw new IllegalArgumentException("No bond exists between the given atoms");
            }
            Bond bond = bonds.get(index);
            if (bond.order() != BondOrder.DOUBLE)
            {
                throw new IllegalArgumentException("Bond between " + first + " and " + second + " is not a double bond");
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

        /**
         * Removes an atom, along with its bonds and any stereo declared for it.
         *
         * @throws IllegalArgumentException if the atom was not added
         */
        public Builder removeAtom(Atom atom)
        {
            requireAdded(atom);
            atoms.remove(indexOfAtom(atom));
            added.remove(atom);
            bonds.removeIf(bond -> {
                boolean incident = bond.first() == atom || bond.second() == atom;
                if (incident)
                {
                    doubleBondStereo.remove(bond);
                }
                return incident;
            });
            chirality.remove(atom);
            return this;
        }

        /**
         * Removes the bond between two atoms, along with its declared stereo.
         *
         * @throws IllegalArgumentException if the atoms are not bonded
         */
        public Builder removeBond(Atom first, Atom second)
        {
            int index = indexOfBond(first, second);
            if (index == -1)
            {
                throw new IllegalArgumentException("No bond exists between the given atoms");
            }
            Bond removed = bonds.remove(index);
            doubleBondStereo.remove(removed);
            return this;
        }

        /**
         * Changes the order of an existing bond.
         *
         * @throws IllegalArgumentException if the atoms are not bonded, or the bond has declared double bond stereo
         */
        public Builder setBondOrder(Atom first, Atom second, BondOrder order)
        {
            int index = indexOfBond(first, second);
            if (index == -1)
            {
                throw new IllegalArgumentException("No bond exists between the given atoms");
            }
            Bond old = bonds.get(index);
            if (doubleBondStereo.containsKey(old))
            {
                throw new IllegalArgumentException("Bond has declared double bond stereo");
            }
            bonds.set(index, new Bond(old.first(), old.second(), order));
            return this;
        }

        public Molecule build()
        {
            return new Molecule(atoms, bonds, chirality, doubleBondStereo);
        }

        private void requireAdded(Atom atom)
        {
            if (!added.contains(atom))
            {
                throw new IllegalArgumentException("Atom was not added to this builder: " + atom);
            }
        }

        /** Returns the index of an atom within {@link #atoms} by reference identity, or {@code -1}. */
        private int indexOfAtom(Atom atom)
        {
            for (int i = 0; i < atoms.size(); i++)
            {
                if (atoms.get(i) == atom)
                {
                    return i;
                }
            }
            return -1;
        }

        /** Returns the index of the bond between two atoms in either direction, or {@code -1}. */
        private int indexOfBond(Atom first, Atom second)
        {
            for (int i = 0; i < bonds.size(); i++)
            {
                Bond bond = bonds.get(i);
                if (bond.matches(first, second))
                {
                    return i;
                }
            }
            return -1;
        }
    }
}
