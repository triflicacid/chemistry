package com.ruben.chemistry.core;

import com.ruben.chemistry.util.DisjointSet;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Splits a {@link Molecule} into its connected fragments, the structures written either side of a {@code .} in SMILES. */
final class MoleculeFragmenter
{
    private MoleculeFragmenter()
    {
    }

    /** Separates a molecule into one sub-molecule per connected fragment, sharing its atoms and bonds so ordering and stereochemistry are kept. */
    static List<Molecule> fragment(Molecule molecule)
    {
        List<Atom> atoms = molecule.atoms();
        if (atoms.isEmpty())
        {
            return List.of();
        }

        Map<Atom, Integer> indices = indexAtoms(atoms);
        DisjointSet groups = joinBondedAtoms(molecule, indices);

        // atoms are walked in molecule order, so keying by the group's root orders fragments by first atom
        Map<Integer, Molecule.Builder> builders = new LinkedHashMap<>();
        for (Atom atom : atoms)
        {
            builders.computeIfAbsent(groups.find(indices.get(atom)), root -> new Molecule.Builder()).addAtom(atom);
        }

        if (builders.size() == 1)
        {
            return List.of(molecule);
        }

        for (Bond bond : molecule.bonds())
        {
            // a bond joins its atoms, so either endpoint identifies the fragment it belongs to
            builderOf(builders, groups, indices, bond.first()).addBond(bond);
        }

        copyStereochemistry(molecule, builders, groups, indices);

        return builders.values().stream().map(Molecule.Builder::build).toList();
    }

    private static void copyStereochemistry(
        Molecule molecule,
        Map<Integer, Molecule.Builder> builders,
        DisjointSet groups,
        Map<Atom, Integer> indices)
    {
        for (Atom atom : molecule.atoms())
        {
            molecule.chiralityOf(atom)
                .ifPresent(chirality -> builderOf(builders, groups, indices, atom)
                        .setChirality(atom, chirality));
        }

        for (Bond bond : molecule.bonds())
        {
            molecule.doubleBondStereoOf(bond)
                    .ifPresent(stereo -> builderOf(builders, groups, indices, bond.first())
                            .setDoubleBondStereo(bond.first(), bond.second(), stereo));
        }
    }

    private static Molecule.Builder builderOf(
        Map<Integer, Molecule.Builder> builders,
        DisjointSet groups,
        Map<Atom, Integer> indices,
        Atom atom)
    {
        return builders.get(groups.find(indices.get(atom)));
    }

    private static Map<Atom, Integer> indexAtoms(List<Atom> atoms)
    {
        Map<Atom, Integer> indices = new IdentityHashMap<>();
        for (int index = 0; index < atoms.size(); index++)
        {
            indices.put(atoms.get(index), index);
        }
        return indices;
    }

    private static DisjointSet joinBondedAtoms(Molecule molecule, Map<Atom, Integer> indices)
    {
        DisjointSet groups = new DisjointSet(indices.size());
        for (Bond bond : molecule.bonds())
        {
            groups.union(indices.get(bond.first()), indices.get(bond.second()));
        }
        return groups;
    }
}
