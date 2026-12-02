package com.ruben.chemistry.canonical;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.core.StereoDeclaration;
import com.ruben.chemistry.core.Stereochemistry;
import com.ruben.chemistry.util.CachedFunction;
import com.ruben.chemistry.util.CachedValue;
import com.ruben.chemistry.util.DisjointSet;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Ranks a molecule's atoms by structural role, counting declared stereochemistry unless {@link #setIgnoreStereochemistry} says otherwise.
 * <p>
 * Ranks come from Morgan-style iterative refinement with deterministic tie-breaking.
 * Interchangeable atoms of a symmetric molecule cannot be told apart, so ranks are canonical only up to that symmetry.
 */
public final class CanonicalRanker implements Ranker, Canonicaliser
{
    private boolean ignoreStereochemistry;
    private Function<Molecule, Canonicalisation> canonicalisations = canonicalisationCache(false);

    @Override
    public Ranking rank(Molecule molecule)
    {
        return canonicalisations.apply(molecule).ranking();
    }

    @Override
    public CanonicalForm canonicalise(Molecule molecule)
    {
        return canonicalisations.apply(molecule).form();
    }

    /** Classifies a molecule's atoms without breaking the ties refinement leaves. */
    public AtomClasses classify(Molecule molecule)
    {
        return canonicalisations.apply(molecule).classes();
    }

    public boolean isIgnoreStereochemistry()
    {
        return ignoreStereochemistry;
    }

    /** Sets whether declared stereochemistry is left out of the ranking. */
    public CanonicalRanker setIgnoreStereochemistry(boolean ignoreStereochemistry)
    {
        this.ignoreStereochemistry = ignoreStereochemistry;
        this.canonicalisations = canonicalisationCache(ignoreStereochemistry);
        return this;
    }

    private static Function<Molecule, Canonicalisation> canonicalisationCache(boolean ignoreStereochemistry)
    {
        return CachedFunction.byIdentity(molecule -> new Canonicalisation(molecule, ignoreStereochemistry));
    }

    /** The ranking work for one molecule. */
    private static final class Canonicalisation
    {
        private final List<Atom> atoms;
        private final Neighbourhood neighbours;

        /** The molecule's declared stereochemistry, empty when ignoring it. */
        private final Stereochemistry stereo;

        /** Shared parities for a molecule declaring none, to avoid allocating per pass. */
        private final int[] noParities;

        /** Each atom's class before neighbours are considered. */
        private final Invariants initial;

        /** Built lazily, as only tie-breaking needs it. */
        private final CachedValue<AtomGraph> graph;

        /** The classes refinement settles on. */
        private final CachedValue<Partition> stable;

        /** Built lazily, as breaking ties searches for symmetries. */
        private final CachedValue<Canonicalised> labelling;

        private final CachedValue<AtomClasses> classes;

        private Canonicalisation(Molecule molecule, boolean ignoreStereochemistry)
        {
            this.atoms = molecule.atoms();

            Map<Atom, Integer> indexOf = new IdentityHashMap<>();
            for (int atom = 0; atom < atoms.size(); atom++)
            {
                indexOf.put(atoms.get(atom), atom);
            }

            this.stereo = ignoreStereochemistry ? Stereochemistry.none(atoms.size()) : molecule.stereochemistry();
            this.noParities = new int[atoms.size()];
            this.neighbours = new Neighbourhood(molecule, atoms, indexOf, stereo);
            this.initial = initialClasses(molecule, atoms, stereo);
            this.graph = new CachedValue<>(() -> new AtomGraph(molecule, atoms, indexOf, stereo));
            this.stable = new CachedValue<>(() -> refineToStability(initial.partition()));
            this.labelling = new CachedValue<>(this::canonicalise);
            this.classes = new CachedValue<>(this::refinedClasses);
        }

        private Ranking ranking()
        {
            return labelling.get().ranking();
        }

        private CanonicalForm form()
        {
            return labelling.get().form().get();
        }

        private AtomClasses classes()
        {
            return classes.get();
        }

        /** Returns each atom's class as refinement leaves it, before ties are broken. */
        private AtomClasses refinedClasses()
        {
            Partition partition = stable.get();
            return new AtomClasses(atoms, partition.classOf(), partition.classes());
        }

        private Canonicalised canonicalise()
        {
            Candidate canonical = breakTies(stable.get());
            return new Canonicalised(new Ranking(ranksByAtom(canonical.classOf())), canonical.form());
        }

        private Map<Atom, Integer> ranksByAtom(int[] classOf)
        {
            Map<Atom, Integer> rankByAtom = new IdentityHashMap<>();
            for (int atom = 0; atom < classOf.length; atom++)
            {
                rankByAtom.put(atoms.get(atom), classOf[atom]);
            }
            return rankByAtom;
        }

        /** Refines a partition until atoms share a class only when bonded to the same classes the same way. */
        private Partition refineToStability(Partition partition)
        {
            while (true)
            {
                Partition refined = refine(partition);
                // no new class means refinement is stable
                if (refined.classes() == partition.classes())
                {
                    return refined;
                }
                partition = refined;
            }
        }

        /** Splits each class by the classes the atoms are bonded to. */
        private Partition refine(Partition partition)
        {
            int[] classOf = partition.classOf();
            long[] keys = neighbours.keysByAtom(classOf);
            int[] parities = parityCodes(classOf);

            // comparing the old class first stops classes merging back together
            return classify(partition.size(), (first, second) ->
            {
                int byClass = Integer.compare(classOf[first], classOf[second]);
                if (byClass != 0)
                {
                    return byClass;
                }
                int byParity = Integer.compare(parities[first], parities[second]);
                return byParity != 0 ? byParity : neighbours.compareKeys(keys, first, second);
            });
        }

        /** Breaks the remaining ties of a refined partition, giving every atom its own class. */
        private Candidate breakTies(Partition partition)
        {
            if (partition.classes() == partition.size())
            {
                int[] classOf = partition.classOf();
                return new Candidate(classOf, new CachedValue<>(() -> canonicalFormOf(classOf)));
            }

            int classToSplit = smallestTiedClass(partition);

            // symmetries found below all preserve these classes
            GraphAutomorphismDetector.AtomEquivalence equivalence = graph.get().equivalence(partition.classOf());
            DisjointSet orbits = new DisjointSet(partition.size());

            int[] tried = new int[partition.size()];
            int triedCount = 0;
            Candidate best = null;

            // trying every tied atom keeps the choice independent of insertion order
            for (int candidate = 0; candidate < partition.size(); candidate++)
            {
                if (partition.classOf()[candidate] != classToSplit)
                {
                    continue;
                }

                // a symmetric image of a tried atom would only repeat its subtree
                if (isInterchangeableWithAny(equivalence, orbits, tried, triedCount, candidate))
                {
                    continue;
                }
                tried[triedCount++] = candidate;

                int[] split = partition.classOf().clone();
                split[candidate] = partition.classes();
                Candidate result = breakTies(refineToStability(new Partition(split, partition.classes() + 1)));

                if (best == null || result.form().get().compareTo(best.form().get()) < 0)
                {
                    best = result;
                }
            }
            return best;
        }

        /** Whether a class-preserving symmetry maps an already tried atom onto the candidate. */
        private boolean isInterchangeableWithAny(
            GraphAutomorphismDetector.AtomEquivalence equivalence,
            DisjointSet orbits,
            int[] tried,
            int triedCount,
            int candidate)
        {
            for (int index = 0; index < triedCount; index++)
            {
                int atom = tried[index];

                // an earlier symmetry may already join the two
                if (orbits.areJoined(atom, candidate))
                {
                    return true;
                }

                Optional<int[]> symmetry = equivalence.findAutomorphism(atom, candidate);
                if (symmetry.isPresent())
                {
                    // every atom pair the symmetry swaps is interchangeable
                    record(orbits, symmetry.get());
                    return true;
                }
            }
            return false;
        }

        /** Returns each atom's declared parity against the classes, as {@link Stereochemistry#parityCodeOf} encodes it. */
        private int[] parityCodes(int[] classOf)
        {
            if (stereo.isEmpty())
            {
                return noParities;
            }

            int[] codes = new int[classOf.length];
            for (int atom = 0; atom < codes.length; atom++)
            {
                codes[atom] = stereo.parityCodeOf(atom, classOf);
            }
            return codes;
        }

        private CanonicalForm canonicalFormOf(int[] classOf)
        {
            int size = classOf.length;
            int[] atomByClass = new int[size];
            for (int atom = 0; atom < size; atom++)
            {
                atomByClass[classOf[atom]] = atom;
            }

            int[] parities = parityCodes(classOf);
            int[] invariantByClass = new int[size];
            int[] parityByClass = new int[size];
            int[] keyOffset = new int[size + 1];
            for (int position = 0; position < size; position++)
            {
                invariantByClass[position] = initial.partition().classOf()[atomByClass[position]];
                parityByClass[position] = parities[atomByClass[position]];
                keyOffset[position + 1] = keyOffset[position] + neighbours.degree(atomByClass[position]);
            }

            long[] keys = new long[keyOffset[size]];
            for (int position = 0; position < size; position++)
            {
                neighbours.writeKeys(atomByClass[position], classOf, keys, keyOffset[position]);
                Arrays.sort(keys, keyOffset[position], keyOffset[position + 1]);
            }
            return new CanonicalForm(initial.byClass(), invariantByClass, parityByClass, keyOffset, keys);
        }
    }

    /** Joins every atom the symmetry moves with its image. */
    private static void record(DisjointSet orbits, int[] symmetry)
    {
        for (int atom = 0; atom < symmetry.length; atom++)
        {
            orbits.union(atom, symmetry[atom]);
        }
    }

    /** Returns the smallest class shared by several atoms, the lowest number winning a tie. */
    private static int smallestTiedClass(Partition partition)
    {
        int[] members = new int[partition.classes()];
        for (int atom = 0; atom < partition.size(); atom++)
        {
            members[partition.classOf()[atom]]++;
        }

        // splitting the smallest tie branches the fewest ways
        int smallest = -1;
        for (int klass = 0; klass < members.length; klass++)
        {
            if (members[klass] > 1 && (smallest < 0 || members[klass] < members[smallest]))
            {
                smallest = klass;
            }
        }

        if (smallest < 0)
        {
            throw new IllegalStateException("No tied class remains to split");
        }
        return smallest;
    }

    /** Classes atoms by their own properties, ignoring neighbours. */
    private static Invariants initialClasses(Molecule molecule, List<Atom> atoms, Stereochemistry stereo)
    {
        AtomInvariant[] invariants = new AtomInvariant[atoms.size()];
        for (int atom = 0; atom < invariants.length; atom++)
        {
            invariants[atom] = AtomInvariant.of(molecule, atoms.get(atom), stereo.roleOf(atom));
        }

        Partition partition = classify(invariants.length, (first, second) -> invariants[first].compareTo(invariants[second]));
        return new Invariants(partition, invariantsByClass(partition, invariants));
    }

    private static List<AtomInvariant> invariantsByClass(Partition partition, AtomInvariant[] invariants)
    {
        AtomInvariant[] byClass = new AtomInvariant[partition.classes()];
        for (int atom = 0; atom < invariants.length; atom++)
        {
            byClass[partition.classOf()[atom]] = invariants[atom];
        }
        return List.of(byClass);
    }

    /** Numbers atoms from zero by a total order, atoms the order cannot separate sharing a number. */
    private static Partition classify(int size, Comparison order)
    {
        Integer[] sorted = new Integer[size];
        for (int atom = 0; atom < size; atom++)
        {
            sorted[atom] = atom;
        }
        // sorting makes class numbers depend on atom properties, not insertion order
        Arrays.sort(sorted, order::compare);

        int[] classOf = new int[size];
        int classes = 0;
        for (int position = 0; position < size; position++)
        {
            if (position > 0 && order.compare(sorted[position - 1], sorted[position]) != 0)
            {
                classes++;
            }
            classOf[sorted[position]] = classes;
        }
        return new Partition(classOf, size == 0 ? 0 : classes + 1);
    }

    /** A total order over atoms, by index. */
    @FunctionalInterface
    private interface Comparison
    {
        int compare(int first, int second);
    }

    /** Every atom's bonds, held as indices so refinement avoids reference lookups. */
    private static final class Neighbourhood
    {
        /** Bits of a key taken by a bond's declared configuration. */
        private static final int CONFIGURATION_BITS = Integer.SIZE - Integer.numberOfLeadingZeros(Stereochemistry.codeCount());

        /** Cumulative bond offsets per atom, with one extra entry marking the end. */
        private final int[] offset;

        private final int[] neighbour;
        private final int[] bondOrder;

        /** Which declared double bond each bond is, numbered as {@link Stereochemistry#doubleBondAt} does. */
        private final int[] doubleBond;

        private final Stereochemistry stereo;

        private Neighbourhood(Molecule molecule, List<Atom> atoms, Map<Atom, Integer> indexOf, Stereochemistry stereo)
        {
            int size = atoms.size();
            this.stereo = stereo;
            this.offset = new int[size + 1];
            for (int atom = 0; atom < size; atom++)
            {
                offset[atom + 1] = offset[atom] + molecule.bondsOf(atoms.get(atom)).size();
            }

            this.neighbour = new int[offset[size]];
            this.bondOrder = new int[offset[size]];
            this.doubleBond = new int[offset[size]];
            for (int atom = 0; atom < size; atom++)
            {
                int at = offset[atom];
                for (Bond bond : molecule.bondsOf(atoms.get(atom)))
                {
                    neighbour[at] = indexOf.get(bond.getOther(atoms.get(atom)));
                    bondOrder[at] = bond.order().ordinal();
                    doubleBond[at] = stereo.doubleBondAt(atom, neighbour[at]);
                    at++;
                }
            }
        }

        private int degree(int atom)
        {
            return offset[atom + 1] - offset[atom];
        }

        /** Returns each atom's bond keys, sorted per atom, laid out in bond-offset order. */
        private long[] keysByAtom(int[] classOf)
        {
            long[] keys = new long[neighbour.length];
            for (int atom = 0; atom < classOf.length; atom++)
            {
                writeKeys(atom, classOf, keys, offset[atom]);
                Arrays.sort(keys, offset[atom], offset[atom + 1]);
            }
            return keys;
        }

        /** Writes an unsorted key per bond of the atom, combining bond order and neighbour class. */
        private void writeKeys(int atom, int[] classOf, long[] keys, int at)
        {
            for (int bond = offset[atom]; bond < offset[atom + 1]; bond++)
            {
                // high bits first, so bond order dominates
                keys[at++] = ((long) bondOrder[bond] << (Integer.SIZE + CONFIGURATION_BITS))
                    | ((long) stereo.configurationCodeOf(doubleBond[bond], classOf) << Integer.SIZE)
                    | classOf[neighbour[bond]];
            }
        }

        /** Compares two atoms' keys lexicographically, the atom with fewer bonds first. */
        private int compareKeys(long[] keys, int first, int second)
        {
            int limit = Math.min(degree(first), degree(second));
            for (int index = 0; index < limit; index++)
            {
                int comparison = Long.compare(keys[offset[first] + index], keys[offset[second] + index]);
                if (comparison != 0)
                {
                    return comparison;
                }
            }
            return Integer.compare(degree(first), degree(second));
        }
    }

    /** Adapts a molecule to the graph automorphism detection works on. */
    private static final class AtomGraph implements GraphAutomorphismDetector.Graph
    {
        private final int[][] bondClasses;
        private final Stereochemistry stereo;

        private AtomGraph(Molecule molecule, List<Atom> atoms, Map<Atom, Integer> indexOf, Stereochemistry stereo)
        {
            this.stereo = stereo;
            this.bondClasses = new int[atoms.size()][atoms.size()];
            for (Bond bond : molecule.bonds())
            {
                // an absent bond is class zero, so real bonds start at one
                int bondClass = bond.order().ordinal() + 1;
                int first = indexOf.get(bond.first());
                int second = indexOf.get(bond.second());

                bondClasses[first][second] = bondClass;
                bondClasses[second][first] = bondClass;
            }
        }

        @Override
        public int atomCount()
        {
            return bondClasses.length;
        }

        @Override
        public int bondClass(int firstAtom, int secondAtom)
        {
            return bondClasses[firstAtom][secondAtom];
        }

        @Override
        public List<StereoDeclaration> stereochemistry()
        {
            return stereo.declarations();
        }

        /** Prepares a symmetry search for one set of atom classes. */
        private GraphAutomorphismDetector.AtomEquivalence equivalence(int[] classOf)
        {
            return GraphAutomorphismDetector.prepare(this, classOf);
        }
    }

    /** A canonical labelling, with the form it gives the molecule computed on first use. */
    private record Canonicalised(Ranking ranking, Supplier<CanonicalForm> form)
    {
    }

    /**
     * Each atom's class under its own properties.
     *
     * @param byClass the properties each class stands for, in class order
     */
    private record Invariants(Partition partition, List<AtomInvariant> byClass)
    {
    }

    /**
     * A classification of a molecule's atoms.
     *
     * @param classOf each atom's class, by atom index
     */
    private record Partition(int[] classOf, int classes)
    {
        private int size()
        {
            return classOf.length;
        }
    }

    /**
     * A fully resolved classification with the form it gives the molecule.
     *
     * @param form computed on first use
     */
    private record Candidate(int[] classOf, Supplier<CanonicalForm> form)
    {
    }
}
