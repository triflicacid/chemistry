package com.ruben.chemistry.formula;

import com.ruben.chemistry.canonical.MoleculeComparator;
import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.util.Span;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * A {@link Molecule}'s fragments gathered into the units written either side of a {@code .}, as in {@code CuSO4.5H2O}.
 *
 * <p>How each unit's structure is written is left to the {@link FormulaSettings} chosen for it.
 */
public final class FragmentedFormula
{
    private final List<FormulaUnit> units;
    private final List<List<Integer>> fragmentsOfUnit;

    private FragmentedFormula(List<Gathered> gathered)
    {
        this.units = gathered.stream().map(Gathered::unit).toList();
        this.fragmentsOfUnit = gathered.stream().map(Gathered::fragments).toList();
    }

    /** Gathers a molecule's fragments into units, merging identical structures, stereochemistry included, into one counted unit. */
    public static FragmentedFormula of(Molecule molecule, FragmentGrouping grouping)
    {
        return of(molecule, grouping, null);
    }

    /**
     * Gathers a molecule's fragments into units.
     *
     * @param structureComparator decides whether two fragments are the same structure
     */
    public static FragmentedFormula of(
        Molecule molecule,
        FragmentGrouping grouping,
        Comparator<Molecule> structureComparator)
    {
        if (grouping == FragmentGrouping.NONE)
        {
            FormulaUnit whole = new FormulaUnit(molecule, 1);
            return new FragmentedFormula(List.of(new Gathered(whole, indices(molecule.fragmentCount()))));
        }

        List<Molecule> fragments = molecule.fragments();
        if (fragments.isEmpty())
        {
            return new FragmentedFormula(List.of());
        }

        List<Gathered> gathered = new ArrayList<>();
        List<Integer> remaining = indices(fragments.size());
        if (grouping == FragmentGrouping.NEUTRAL_UNITS)
        {
            List<Integer> ions = new ArrayList<>();
            List<Integer> neutral = new ArrayList<>();
            for (int position : remaining)
            {
                if (isCharged(fragments.get(position)))
                {
                    ions.add(position);
                }
                else
                {
                    neutral.add(position);
                }
            }
            if (!ions.isEmpty())
            {
                FormulaUnit unit = new FormulaUnit(combine(ions.stream().map(fragments::get).toList()), 1);
                gathered.add(new Gathered(unit, List.copyOf(ions)));

                // the ions form one unit, leaving only the uncharged fragments to gather
                remaining = neutral;
            }
        }
        gathered.addAll(gatherIdentical(fragments, remaining, structureComparator));

        return new FragmentedFormula(gathered);
    }

    private static List<Integer> indices(int count)
    {
        return IntStream.range(0, count).boxed().toList();
    }

    private static boolean isCharged(Molecule fragment)
    {
        return MolecularFormula.of(fragment).charge() != 0;
    }

    /** Joins fragments, at least one, into one disconnected structure, or returns the fragment itself if there is only one. */
    private static Molecule combine(List<Molecule> fragments)
    {
        if (fragments.size() == 1)
        {
            return fragments.getFirst();
        }

        Molecule.Builder builder = new Molecule.Builder();
        fragments.forEach(fragment -> fragment.atoms().forEach(builder::addAtom));
        fragments.forEach(fragment -> fragment.bonds().forEach(builder::addBond));
        fragments.forEach(fragment -> copyStereochemistry(fragment, builder));
        return builder.build();
    }

    private static void copyStereochemistry(Molecule fragment, Molecule.Builder builder)
    {
        for (Atom atom : fragment.atoms())
        {
            fragment.chiralityOf(atom).ifPresent(chirality -> builder.setChirality(atom, chirality));
        }
        for (Bond bond : fragment.bonds())
        {
            fragment.doubleBondStereoOf(bond)
                .ifPresent(stereo -> builder.setDoubleBondStereo(bond.first(), bond.second(), stereo));
        }
    }

    /**
     * Gathers fragments the comparator finds no difference between into one counted unit.
     *
     * @param fragments every fragment of the molecule, indexed as the molecule holds them
     * @param positions the indices of the fragments to gather
     * @return one unit per distinct structure, with the fragments it was gathered from
     */
    private static List<Gathered> gatherIdentical(
        List<Molecule> fragments,
        List<Integer> positions,
        Comparator<Molecule> structureComparator)
    {
        Comparator<Molecule> structure = structureComparator == null ? new MoleculeComparator() : structureComparator;

        List<Molecule> representatives = new ArrayList<>();
        List<List<Integer>> members = new ArrayList<>();
        for (int position : positions)
        {
            Molecule fragment = fragments.get(position);
            int index = indexOfMatching(representatives, fragment, structure);
            if (index == -1)
            {
                representatives.add(fragment);
                members.add(new ArrayList<>(List.of(position)));
            }
            else
            {
                members.get(index).add(position);
            }
        }

        List<Gathered> gathered = new ArrayList<>();
        for (int index = 0; index < representatives.size(); index++)
        {
            List<Integer> gatheredFrom = List.copyOf(members.get(index));
            gathered.add(new Gathered(new FormulaUnit(representatives.get(index), gatheredFrom.size()), gatheredFrom));
        }
        return gathered;
    }

    /** Returns the index of the matching representative, or {@code -1} if the structure is new. */
    private static int indexOfMatching(List<Molecule> representatives, Molecule fragment, Comparator<Molecule> structure)
    {
        for (int index = 0; index < representatives.size(); index++)
        {
            if (structure.compare(representatives.get(index), fragment) == 0)
            {
                return index;
            }
        }
        return -1;
    }

    public List<FormulaUnit> units()
    {
        return units;
    }

    public int unitCount()
    {
        return units.size();
    }

    /**
     * Returns the indices in {@link Molecule#fragments()} of the fragments a unit was gathered from, all five waters for {@code 5H2O}.
     *
     * @throws IndexOutOfBoundsException if there is no such unit
     */
    public List<Integer> fragmentsOf(int unitIndex)
    {
        return fragmentsOfUnit.get(unitIndex);
    }

    /**
     * A fragmented formula as text, with each unit located in it.
     *
     * @param unitSpans where each unit is written in {@code text}, in written order
     */
    public record Rendered(String text, List<Span> unitSpans)
    {
    }

    /** Writes the units joined by a {@code .}, or a middle dot in Unicode style, each with the settings {@code renderers} chooses. */
    public String render(FormulaStyle style, Function<FormulaUnit, FormulaSettings> renderers)
    {
        return renderWithSpans(style, renderers).text();
    }

    /** Writes the formula as {@link #render} does, reporting where each unit landed. */
    public Rendered renderWithSpans(FormulaStyle style, Function<FormulaUnit, FormulaSettings> renderers)
    {
        String separator = style.unicode() ? String.valueOf(Unicode.MIDDLE_DOT) : ".";
        StringBuilder text = new StringBuilder();
        List<Span> spans = new ArrayList<>();
        for (int index = 0; index < units.size(); index++)
        {
            if (index > 0)
            {
                text.append(separator);
            }
            int start = text.length();
            FormulaUnit unit = units.get(index);
            text.append(unit.render(inStyle(renderers.apply(unit), style)));
            spans.add(new Span(start, text.length()));
        }
        return new Rendered(text.toString(), List.copyOf(spans));
    }

    /** Returns the settings, in Unicode exactly when the whole formula is. */
    private static FormulaSettings inStyle(FormulaSettings settings, FormulaStyle style)
    {
        return settings.withStyle(settings.style().withUnicode(style.unicode()));
    }

    @Override
    public String toString()
    {
        return render(FormulaStyle.PLAIN, unit -> FormulaSettings.molecular());
    }

    /** Returns the formula in Unicode, e.g. {@code CuSO₄·5H₂O}. */
    public String toUnicode()
    {
        return render(FormulaStyle.UNICODE, unit -> FormulaSettings.molecular());
    }

    /**
     * A unit paired with the fragments it was gathered from.
     *
     * @param fragments indices of the fragments it was gathered from
     */
    private record Gathered(FormulaUnit unit, List<Integer> fragments)
    {
    }
}
