package com.ruben.chemistry.render;

import com.ruben.chemistry.core.Molecule;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;

/**
 * A laid-out {@link Molecule}.
 *
 * @param atoms in placement-index order
 * @param bonds referring to atoms by placement index
 * @param rings referring to atoms by placement index
 * @param fragments one frame per disconnected part, in index order
 */
public record Depiction(List<AtomPlacement> atoms, List<BondPlacement> bonds, List<RingPlacement> rings, List<FragmentFrame> fragments)
{
    /** The distance between two bonded atoms, the unit of depiction space. */
    public static final double BOND_LENGTH = 1.0;

    /** The distance between an atom and a hydrogen hanging off it. */
    public static final double HYDROGEN_BOND_LENGTH = 0.7;

    /** Largest difference in bond lengths for two drawings to look the same. */
    private static final double SAME_SHAPE_TOLERANCE = 0.05;

    public Depiction
    {
        atoms = List.copyOf(atoms);
        bonds = List.copyOf(bonds);
        rings = List.copyOf(rings);
        fragments = List.copyOf(fragments);

        for (int index = 0; index < atoms.size(); index++)
        {
            if (atoms.get(index).placementIndex() != index)
            {
                throw new IllegalArgumentException("Atom at position " + index + " reports index " + atoms.get(index).placementIndex());
            }
        }
        for (int index = 0; index < fragments.size(); index++)
        {
            if (fragments.get(index).index() != index)
            {
                throw new IllegalArgumentException("Fragment at position " + index + " reports index " + fragments.get(index).index());
            }
        }
        for (AtomPlacement atom : atoms)
        {
            if (atom.fragment() >= fragments.size())
            {
                throw new IllegalArgumentException("Atom " + atom.placementIndex() + " is in fragment " + atom.fragment() + ", but there are only " + fragments.size() + " fragments");
            }
        }
        for (BondPlacement bond : bonds)
        {
            requireAtom(atoms, bond.first());
            requireAtom(atoms, bond.second());
        }
        for (RingPlacement ring : rings)
        {
            for (int member : ring.atoms())
            {
                requireAtom(atoms, member);
            }
        }
    }

    public Depiction(List<AtomPlacement> atoms, List<BondPlacement> bonds, List<RingPlacement> rings)
    {
        this(atoms, bonds, rings, framesOf(atoms));
    }

    public Depiction(List<AtomPlacement> atoms, List<BondPlacement> bonds)
    {
        this(atoms, bonds, List.of());
    }

    /** A depiction of nothing. */
    public static Depiction empty()
    {
        return new Depiction(List.of(), List.of(), List.of(), List.of());
    }

    /** The atom with the given placement index. */
    public AtomPlacement atom(int placementIndex)
    {
        return atoms.get(placementIndex);
    }

    /** The bond at the given position in {@link #bonds()}. */
    public BondPlacement bond(int placementIndex)
    {
        return bonds.get(placementIndex);
    }

    /**
     * The bond drawn between two atoms, whichever way round.
     *
     * @throws NoSuchElementException if no bond was drawn between them
     */
    public BondPlacement bondBetween(int first, int second)
    {
        return bonds.stream()
                .filter(bond -> (bond.first() == first && bond.second() == second)
                        || (bond.first() == second && bond.second() == first))
                .findFirst()
                .orElseThrow(() -> new NoSuchElementException("No bond was drawn between " + first + " and " + second));
    }

    /** The smallest rectangle containing every atom, or {@link Bounds#EMPTY} if there are none. */
    public Bounds bounds()
    {
        return Bounds.around(atoms.stream().map(AtomPlacement::position).toList());
    }

    /** Whether another depiction has the same shape, up to rotation, reflection and a small distance difference. */
    public boolean looksLike(Depiction other)
    {
        if (atoms.size() != other.atoms.size() || fragments.size() != other.fragments.size())
        {
            return false;
        }
        for (int fragment = 0; fragment < fragments.size(); fragment++)
        {
            double[] mine = sortedDistances(fragment);
            double[] theirs = other.sortedDistances(fragment);
            if (mine.length != theirs.length)
            {
                return false;
            }
            for (int index = 0; index < mine.length; index++)
            {
                if (Math.abs(mine[index] - theirs[index]) > SAME_SHAPE_TOLERANCE)
                {
                    return false;
                }
            }
        }
        return true;
    }

    /** The distances between every pair of a fragment's atoms, smallest first. */
    private double[] sortedDistances(int fragment)
    {
        List<Point> points = atoms.stream().filter(atom -> atom.fragment() == fragment).map(AtomPlacement::position).toList();
        double[] distances = new double[points.size() * (points.size() - 1) / 2];
        int next = 0;
        for (int first = 0; first < points.size(); first++)
        {
            for (int second = first + 1; second < points.size(); second++)
            {
                distances[next++] = Math.hypot(points.get(first).x() - points.get(second).x(), points.get(first).y() - points.get(second).y());
            }
        }
        Arrays.sort(distances);
        return distances;
    }

    public boolean isEmpty()
    {
        return atoms.isEmpty();
    }

    /** A frame per fragment, bounding the atoms in it. */
    private static List<FragmentFrame> framesOf(List<AtomPlacement> atoms)
    {
        int count = atoms.stream().mapToInt(atom -> atom.fragment() + 1).max().orElse(0);
        List<FragmentFrame> frames = new ArrayList<>(count);
        for (int fragment = 0; fragment < count; fragment++)
        {
            int index = fragment;
            frames.add(new FragmentFrame(index, Bounds.around(atoms.stream()
                .filter(atom -> atom.fragment() == index)
                .map(AtomPlacement::position)
                .toList())));
        }
        return frames;
    }

    private static void requireAtom(List<AtomPlacement> atoms, int index)
    {
        if (index >= atoms.size())
        {
            throw new IllegalArgumentException("Bond refers to atom " + index + ", but there are only " + atoms.size() + " atoms");
        }
    }
}
