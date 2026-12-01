package com.ruben.chemistry.server.molecule;

import com.ruben.chemistry.canonical.CanonicalRanker;
import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.Elements;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.core.PiSystem;
import com.ruben.chemistry.core.RingAnalysis;
import com.ruben.chemistry.formula.FormulaSettings;
import com.ruben.chemistry.formula.FormulaStyle;
import com.ruben.chemistry.formula.FragmentGrouping;
import com.ruben.chemistry.formula.FragmentedFormula;
import com.ruben.chemistry.formula.MolecularFormula;
import com.ruben.chemistry.notation.Notation;
import com.ruben.chemistry.render.MoleculeSnapshot;
import com.ruben.chemistry.smiles.SmilesWriter;
import com.ruben.chemistry.util.Span;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Metadata of a molecule.
 *
 * @param smiles the SMILES it was parsed from; atom spans are positions in it
 * @param canonicalSmiles canonical SMILES; canonical spans are positions in it
 * @param atoms indexed as {@link Molecule#atoms()}
 * @param bonds indexed as {@link Molecule#bonds()}
 * @param systems conjugated pi systems, each a ring or set of fused rings
 * @param fragments indexed as {@link Molecule#fragments()}
 */
public record MoleculeMetadata(String smiles, String canonicalSmiles, FormulaInfo formula, List<AtomInfo> atoms,
                               List<BondInfo> bonds, List<RingInfo> rings, List<SystemInfo> systems,
                               List<FragmentInfo> fragments)
{
    /**
     * @param atomicNumber null if the element has none (e.g. a wildcard)
     * @param isotope mass number, or null if unspecified
     * @param rings indices into {@link MoleculeMetadata#rings()}
     * @param span position in {@link MoleculeMetadata#smiles()}
     * @param canonicalSpan position in {@link MoleculeMetadata#canonicalSmiles()}
     */
    public record AtomInfo(
            int index,
            String element,
            Integer atomicNumber,
            Integer isotope,
            int charge,
            int hydrogens,
            int valence,
            boolean aromatic,
            List<Integer> rings,
            int fragment,
            Span span,
            Span canonicalSpan)
    {
    }

    /**
     * @param order {@code single}, {@code double}, {@code triple}, {@code quadruple} or {@code aromatic}
     * @param rings indices into {@link MoleculeMetadata#rings()}
     * @param spans positions in {@link MoleculeMetadata#smiles()}: empty for an unwritten chain bond, one per end for a ring closure
     * @param canonicalSpans as {@code spans}, in {@link MoleculeMetadata#canonicalSmiles()}
     */
    public record BondInfo(int index, int first, int second, String order, List<Integer> rings, List<Span> spans,
                           List<Span> canonicalSpans)
    {
    }

    /**
     * @param notation {@code aromatic}, {@code mixed} or {@code plain}, by how many of its bonds are written aromatic
     * @param system index into {@link MoleculeMetadata#systems()}, or null if its atoms cannot all join one
     * @param smiles canonical SMILES of the ring on its own
     * @param formula Unicode molecular formula of the ring on its own
     * @param spans positions of {@code atoms} in {@code smiles}, in the same order
     */
    public record RingInfo(int index, int size, String notation, Integer system, List<Integer> atoms,
                           List<Integer> bonds, String smiles, String formula, List<Span> spans)
    {
    }

    /**
     * A conjugated pi system, aromatic when its bonds can be kekulised; the electron count is reported but does not decide it
     * (pyrene has 16 pi electrons yet is as aromatic as benzene).
     *
     * @param aromaticity {@code aromatic}, {@code antiaromatic} or {@code nonaromatic}
     * @param rings indices into {@link MoleculeMetadata#rings()}
     */
    public record SystemInfo(int index, String aromaticity, boolean kekulisable, int piElectrons, int ringCount,
                             List<Integer> atoms, List<Integer> bonds, List<Integer> rings)
    {
    }

    /**
     * A molecule's Unicode formulae.
     *
     * @param components one unit per fragment, e.g. {@code Cu²⁺·SO₄²⁻·5H₂O}
     * @param neutralUnits charged fragments combined into uncharged units, e.g. {@code CuSO₄·5H₂O}
     */
    public record FormulaInfo(String molecular, String empirical, String condensed, FragmentedInfo components,
                              FragmentedInfo neutralUnits)
    {
    }

    /** A formula of units separated by middle dots. */
    public record FragmentedInfo(String text, List<UnitInfo> units)
    {
    }

    /**
     * @param span position in the formula's text, count included
     * @param fragments indices into {@link MoleculeMetadata#fragments()}
     */
    public record UnitInfo(Span span, int count, List<Integer> fragments)
    {
    }

    /** @param smiles canonical SMILES of the fragment on its own */
    public record FragmentInfo(int index, List<Integer> atoms, List<Integer> bonds, String smiles, String formula, int charge)
    {
    }

    /**
     * @param source the SMILES it was parsed from, with atom and bond positions
     * @param canonical canonical SMILES, with atom and bond positions
     */
    public static MoleculeMetadata of(Molecule molecule, Notation source, Notation canonical)
    {
        MoleculeSnapshot snapshot = MoleculeSnapshot.of(molecule);
        List<Atom> moleculeAtoms = molecule.atoms();
        List<Bond> moleculeBonds = molecule.bonds();

        Map<Atom, Integer> indexOfAtom = new IdentityHashMap<>();
        for (int index = 0; index < moleculeAtoms.size(); index++)
        {
            indexOfAtom.put(moleculeAtoms.get(index), index);
        }
        Map<Bond, Integer> indexOfBond = new IdentityHashMap<>();
        for (int index = 0; index < moleculeBonds.size(); index++)
        {
            indexOfBond.put(moleculeBonds.get(index), index);
        }

        List<PiSystem> moleculeSystems = molecule.piSystems();
        Map<PiSystem, Integer> indexOfSystem = new IdentityHashMap<>();
        for (int index = 0; index < moleculeSystems.size(); index++)
        {
            indexOfSystem.put(moleculeSystems.get(index), index);
        }

        List<List<Integer>> ringsOfAtom = emptyLists(moleculeAtoms.size());
        List<List<Integer>> ringsOfBond = emptyLists(moleculeBonds.size());
        List<List<Integer>> ringsOfSystem = emptyLists(moleculeSystems.size());
        List<RingInfo> rings = new ArrayList<>();
        for (Molecule ring : molecule.rings())
        {
            int index = rings.size();
            List<Integer> atoms = ring.atoms().stream().map(indexOfAtom::get).toList();
            List<Integer> bonds = bondIndices(molecule, indexOfBond, ring.bonds());
            atoms.forEach(atom -> ringsOfAtom.get(atom).add(index));
            bonds.forEach(bond -> ringsOfBond.get(bond).add(index));
            SmilesWriter writer = new SmilesWriter(ring).setRanker(new CanonicalRanker());
            String ringSmiles = writer.write();
            List<Span> spans = ring.atoms().stream().map(writer.atomSpans()::get).toList();
            RingAnalysis analysis = molecule.ringAnalysisOf(ring);
            Integer system = analysis.system().map(indexOfSystem::get).orElse(null);
            if (system != null)
            {
                ringsOfSystem.get(system).add(index);
            }
            rings.add(new RingInfo(index, atoms.size(), name(analysis.notation()), system,
                    atoms, bonds, ringSmiles, MolecularFormula.of(ring).toUnicode(), spans));
        }

        List<SystemInfo> systems = new ArrayList<>();
        for (int index = 0; index < moleculeSystems.size(); index++)
        {
            PiSystem system = moleculeSystems.get(index);
            systems.add(new SystemInfo(index, name(system.aromaticity()), system.isKekulisable(),
                    system.piElectrons(), system.rings(),
                    system.atoms().stream().map(indexOfAtom::get).toList(),
                    system.bonds().stream().map(indexOfBond::get).toList(),
                    ringsOfSystem.get(index)));
        }

        List<AtomInfo> atoms = new ArrayList<>();
        for (int index = 0; index < moleculeAtoms.size(); index++)
        {
            Atom atom = moleculeAtoms.get(index);
            atoms.add(new AtomInfo(
                    index,
                    atom.element(),
                    atomicNumberOf(atom.element()),
                    boxed(atom.isotope()),
                    atom.charge(),
                    molecule.totalHydrogenCount(atom),
                    molecule.valence(atom),
                    atom.aromatic(),
                    ringsOfAtom.get(index),
                    snapshot.getFragmentIndexOf(index),
                    source.atomSpans().get(atom),
                    canonical.atomSpans().get(atom)));
        }
        List<BondInfo> bonds = new ArrayList<>();
        for (int index = 0; index < moleculeBonds.size(); index++)
        {
            Bond bond = moleculeBonds.get(index);
            bonds.add(new BondInfo(index, indexOfAtom.get(bond.first()), indexOfAtom.get(bond.second()),
                    bond.order().name().toLowerCase(Locale.ROOT), ringsOfBond.get(index),
                    source.bondSpans().getOrDefault(bond, List.of()),
                    canonical.bondSpans().getOrDefault(bond, List.of())));
        }
        return new MoleculeMetadata(source.smiles(), canonical.smiles(), formulaOf(molecule), atoms, bonds, rings,
                systems, fragmentsOf(molecule, snapshot, canonical, indexOfAtom, indexOfBond));
    }

    /** Maps a sub-molecule's bonds to the molecule's own bond indices. */
    private static List<Integer> bondIndices(Molecule molecule, Map<Bond, Integer> indexOfBond, List<Bond> bonds)
    {
        return bonds.stream()
                .map(copy -> molecule.bondsOf(copy.first()).stream()
                        .filter(own -> own.getOther(copy.first()) == copy.second())
                        .findFirst().orElseThrow())
                .map(indexOfBond::get)
                .toList();
    }

    private static FormulaInfo formulaOf(Molecule molecule)
    {
        MolecularFormula molecular = MolecularFormula.of(molecule);
        return new FormulaInfo(
                molecular.toUnicode(),
                molecular.empirical().toUnicode(),
                FormulaSettings.condensed().withStyle(FormulaStyle.UNICODE).write(molecule),
                fragmentedOf(molecule, FragmentGrouping.COMPONENTS),
                fragmentedOf(molecule, FragmentGrouping.NEUTRAL_UNITS));
    }

    private static FragmentedInfo fragmentedOf(Molecule molecule, FragmentGrouping grouping)
    {
        FragmentedFormula formula = FragmentedFormula.of(molecule, grouping);
        FragmentedFormula.Rendered rendered = formula.renderWithSpans(FormulaStyle.UNICODE, unit -> FormulaSettings.molecular());

        List<UnitInfo> units = new ArrayList<>();
        for (int index = 0; index < formula.unitCount(); index++)
        {
            units.add(new UnitInfo(rendered.unitSpans().get(index), formula.units().get(index).count(), formula.fragmentsOf(index)));
        }
        return new FragmentedInfo(rendered.text(), units);
    }

    private static List<FragmentInfo> fragmentsOf(
            Molecule molecule,
            MoleculeSnapshot snapshot,
            Notation canonical,
            Map<Atom, Integer> indexOfAtom,
            Map<Bond, Integer> indexOfBond)
    {
        int count = snapshot.getFragmentCount();
        List<FragmentInfo> fragments = new ArrayList<>();
        for (int index = 0; index < count; index++)
        {
            Molecule fragment = snapshot.getFragment(index);
            MolecularFormula formula = MolecularFormula.of(fragment);

            // a single fragment's canonical SMILES is the molecule's
            String smiles = count == 1
                    ? canonical.smiles()
                    : new SmilesWriter(fragment).setRanker(new CanonicalRanker()).write();
            fragments.add(new FragmentInfo(
                    index,
                    fragment.atoms().stream().map(indexOfAtom::get).toList(),
                    bondIndices(molecule, indexOfBond, fragment.bonds()),
                    smiles,
                    formula.toUnicode(),
                    formula.charge()));
        }
        return fragments;
    }

    private static List<List<Integer>> emptyLists(int count)
    {
        List<List<Integer>> lists = new ArrayList<>(count);
        for (int index = 0; index < count; index++)
        {
            lists.add(new ArrayList<>());
        }
        return lists;
    }

    private static Integer atomicNumberOf(String element)
    {
        try
        {
            return Elements.atomicNumberOf(element);
        }
        catch (IllegalArgumentException unknown)
        {
            return null;
        }
    }

    private static Integer boxed(OptionalInt value)
    {
        return value.isPresent() ? value.getAsInt() : null;
    }

    private static String name(Enum<?> value)
    {
        return value.name().toLowerCase(Locale.ROOT);
    }
}
