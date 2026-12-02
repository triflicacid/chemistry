package com.ruben.chemistry.formula;

import com.ruben.chemistry.canonical.CanonicalRanker;
import com.ruben.chemistry.canonical.Ranker;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.query.Query;

import java.util.Map;
import java.util.function.Function;

/** Configuration for writing a molecular formula, with options beyond {@link FormulaStyle} such as condensed formulae. */
public sealed interface FormulaSettings
{
    FormulaStyle style();

    /** Returns these settings with {@code style} replaced. */
    FormulaSettings withStyle(FormulaStyle style);

    /** Writes a molecule's formula as these settings describe. */
    String write(Molecule molecule);

    /** Default settings for a molecular formula, e.g. {@code C2H6O}. */
    static Molecular molecular()
    {
        return new Molecular(FormulaStyle.PLAIN, false);
    }

    /** Default settings writing fragments as separate units, e.g. {@code CuSO4.5H2O}. */
    static Fragmented fragmented()
    {
        return new Fragmented(FormulaStyle.PLAIN, FragmentGrouping.NEUTRAL_UNITS, unit -> molecular());
    }

    /** Default settings for a condensed structural formula, e.g. {@code CH3CH2OH}. */
    static Condensed condensed()
    {
        return new Condensed(FormulaStyle.PLAIN, true, true, Condensed.DEFAULT_MINIMUM_REPEAT, null);
    }

    /**
     * The choices made when writing a {@link MolecularFormula}.
     *
     * @param empirical whether to reduce the counts to their simplest ratio, e.g. {@code CH2O} rather than {@code C6H12O6}
     */
    record Molecular(FormulaStyle style, boolean empirical) implements FormulaSettings
    {
        @Override
        public Molecular withStyle(FormulaStyle style)
        {
            return new Molecular(style, empirical);
        }

        @Override
        public String write(Molecule molecule)
        {
            MolecularFormula formula = MolecularFormula.of(molecule);
            return (empirical ? formula.empirical() : formula).render(style);
        }

        public Molecular withEmpirical(boolean empirical)
        {
            return new Molecular(style, empirical);
        }
    }

    /**
     * The choices made when writing fragments as units joined by a {@code .}, e.g. {@code CuSO4.5H2O}.
     *
     * @param renderers the settings to write each unit with, chosen per unit
     */
    record Fragmented(
        FormulaStyle style,
        FragmentGrouping grouping,
        Function<FormulaUnit, FormulaSettings> renderers) implements FormulaSettings
    {
        @Override
        public Fragmented withStyle(FormulaStyle style)
        {
            return new Fragmented(style, grouping, renderers);
        }

        @Override
        public String write(Molecule molecule)
        {
            return FragmentedFormula.of(molecule, grouping).render(style, renderers);
        }

        public Fragmented withGrouping(FragmentGrouping grouping)
        {
            return new Fragmented(style, grouping, renderers);
        }

        /** Chooses how each unit is written. */
        public Fragmented withRenderers(Function<FormulaUnit, FormulaSettings> renderers)
        {
            return new Fragmented(style, grouping, renderers);
        }

        /** Writes every unit with the same settings. */
        public Fragmented withRenderer(FormulaSettings settings)
        {
            return withRenderers(UnitRenderers.alike(settings));
        }
    }

    /**
     * The choices made when writing a condensed structural formula.
     *
     * @param renderBondSymbols whether to write symbols for bonds above single order, so ethene is {@code CH2=CH2}
     * @param collapseRepeats whether to collapse runs of interchangeable groups, so hexane is {@code CH3(CH2)4CH3}
     * @param minimumRepeat the shortest run to collapse, at least two, ignored unless {@code collapseRepeats}
     * @param ranker orders atoms and branches, or {@code null} to follow build order
     */
    record Condensed(
        FormulaStyle style,
        boolean renderBondSymbols,
        boolean collapseRepeats,
        int minimumRepeat,
        Ranker ranker) implements FormulaSettings
    {
        /** The default shortest run of interchangeable groups collapsed. */
        public static final int DEFAULT_MINIMUM_REPEAT = 2;

        public Condensed
        {
            if (minimumRepeat < 2)
            {
                throw new IllegalArgumentException("a repeat group stands for at least two groups: " + minimumRepeat);
            }
        }

        @Override
        public Condensed withStyle(FormulaStyle style)
        {
            return new Condensed(style, renderBondSymbols, collapseRepeats, minimumRepeat, ranker);
        }

        @Override
        public String write(Molecule molecule)
        {
            return new CondensedFormulaWriter(molecule)
                .setUnicode(style.unicode())
                .setElementOrder(style.elementOrder())
                .setIsotopeStyle(style.isotopeStyle())
                .setRenderBondSymbols(renderBondSymbols)
                .setCollapseRepeats(collapseRepeats)
                .setMinimumRepeat(minimumRepeat)
                .setRanker(ranker)
                .write();
        }

        public Condensed withRenderBondSymbols(boolean renderBondSymbols)
        {
            return new Condensed(style, renderBondSymbols, collapseRepeats, minimumRepeat, ranker);
        }

        public Condensed withCollapseRepeats(boolean collapseRepeats)
        {
            return new Condensed(style, renderBondSymbols, collapseRepeats, minimumRepeat, ranker);
        }

        /**
         * Sets the shortest run to collapse, which must also save characters, so butane stays {@code CH3CH2CH2CH3}.
         *
         * @param minimumRepeat at least two
         * @throws IllegalArgumentException if {@code minimumRepeat} is below two
         */
        public Condensed withMinimumRepeat(int minimumRepeat)
        {
            return new Condensed(style, renderBondSymbols, collapseRepeats, minimumRepeat, ranker);
        }

        public Condensed withRanker(Ranker ranker)
        {
            return new Condensed(style, renderBondSymbols, collapseRepeats, minimumRepeat, ranker);
        }

        /** Orders atoms and branches by a {@link CanonicalRanker}. */
        public Condensed canonical()
        {
            return withRanker(new CanonicalRanker());
        }
    }
}
