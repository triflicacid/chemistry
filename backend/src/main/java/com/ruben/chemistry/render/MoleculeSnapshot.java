package com.ruben.chemistry.render;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.Molecule;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Resolves the indices a {@link Depiction} carries back to the {@link Molecule} it was drawn from. */
public final class MoleculeSnapshot
{
    private final Molecule origin;

    /** The origin's fragments, which share its atoms and bonds. */
    private final List<Molecule> fragments;

    /** The fragment of each atom, by atom index. */
    private final int[] fragmentOfAtom;

    /** The atom indices, by reference identity. */
    private final Map<Atom, Integer> atomIndices = new IdentityHashMap<>();

    private MoleculeSnapshot(Molecule origin)
    {
        this.origin = origin;
        this.fragments = origin.fragments();

        List<Atom> atoms = origin.atoms();
        for (int index = 0; index < atoms.size(); index++)
        {
            atomIndices.put(atoms.get(index), index);
        }

        // fragments share the origin's atoms, so identity says which fragment an atom is in
        this.fragmentOfAtom = new int[atoms.size()];
        for (int fragment = 0; fragment < fragments.size(); fragment++)
        {
            for (Atom atom : fragments.get(fragment).atoms())
            {
                fragmentOfAtom[atomIndices.get(atom)] = fragment;
            }
        }
    }

    public static MoleculeSnapshot of(Molecule origin)
    {
        return new MoleculeSnapshot(Objects.requireNonNull(origin, "origin"));
    }

    public Molecule getOrigin()
    {
        return origin;
    }

    /**
     * The atom at an index into {@link Molecule#atoms()}.
     *
     * @throws IndexOutOfBoundsException if there is no such atom
     */
    public Atom getAtom(int atomIndex)
    {
        return origin.atoms().get(requireAtom(atomIndex));
    }

    /**
     * The bond at an index into {@link Molecule#bonds()}.
     *
     * @throws IndexOutOfBoundsException if there is no such bond
     */
    public Bond getBond(int bondIndex)
    {
        int count = origin.bonds().size();
        if (bondIndex < 0 || bondIndex >= count)
        {
            throw new IndexOutOfBoundsException("Bond index " + bondIndex + " is out of range, as there are " + count + " bonds");
        }
        return origin.bonds().get(bondIndex);
    }

    public int getFragmentCount()
    {
        return fragments.size();
    }

    /**
     * The fragment at an index, which is the origin itself if the molecule has only one.
     *
     * @throws IndexOutOfBoundsException if there is no such fragment
     */
    public Molecule getFragment(int fragmentIndex)
    {
        if (fragmentIndex < 0 || fragmentIndex >= fragments.size())
        {
            throw new IndexOutOfBoundsException("Fragment index " + fragmentIndex + " is out of range, as there are " + fragments.size() + " fragments");
        }
        return fragments.get(fragmentIndex);
    }

    /**
     * The index of the fragment an atom is in.
     *
     * @throws IndexOutOfBoundsException if there is no such atom
     */
    public int getFragmentIndexOf(int atomIndex)
    {
        return fragmentOfAtom[requireAtom(atomIndex)];
    }

    /**
     * The fragment an atom is in.
     *
     * @throws IndexOutOfBoundsException if there is no such atom
     */
    public Molecule getFragmentOf(int atomIndex)
    {
        return fragments.get(getFragmentIndexOf(atomIndex));
    }

    /**
     * The index of the fragment a bond is in.
     *
     * @throws IndexOutOfBoundsException if there is no such bond
     */
    public int getFragmentIndexOfBond(int bondIndex)
    {
        // either end of a bond says which fragment it is in
        return fragmentOfAtom[atomIndices.get(getBond(bondIndex).first())];
    }

    /**
     * The fragment a bond is in.
     *
     * @throws IndexOutOfBoundsException if there is no such bond
     */
    public Molecule getFragmentOfBond(int bondIndex)
    {
        return fragments.get(getFragmentIndexOfBond(bondIndex));
    }

    private int requireAtom(int atomIndex)
    {
        if (atomIndex < 0 || atomIndex >= fragmentOfAtom.length)
        {
            throw new IndexOutOfBoundsException("Atom index " + atomIndex + " is out of range, as there are " + fragmentOfAtom.length + " atoms");
        }
        return atomIndex;
    }
}
