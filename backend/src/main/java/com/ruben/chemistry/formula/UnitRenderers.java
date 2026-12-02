package com.ruben.chemistry.formula;

import com.ruben.chemistry.query.MoleculeQuery;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Ways of choosing the {@link FormulaSettings} for each {@link FormulaUnit} of a fragmented formula. */
public final class UnitRenderers
{
    private UnitRenderers()
    {
    }

    /** Chooses the same settings for every unit. */
    public static Function<FormulaUnit, FormulaSettings> alike(FormulaSettings settings)
    {
        return unit -> settings;
    }

    /** Begins a chain of rules tried in the order given, to be closed by {@link Rules#otherwise}. */
    public static Rules when(MoleculeQuery query, FormulaSettings settings)
    {
        return new Rules().add(query, settings);
    }

    /** A chain of pattern rules, tried in turn until one matches the unit. */
    public static final class Rules
    {
        private final List<MoleculeQuery> queries = new ArrayList<>();
        private final List<FormulaSettings> choices = new ArrayList<>();

        private Rules()
        {
        }

        /** Adds a rule tried after those already given. */
        public Rules when(MoleculeQuery query, FormulaSettings settings)
        {
            return add(query, settings);
        }

        /** Closes the chain, writing a unit matching no rule with {@code fallback}. */
        public Function<FormulaUnit, FormulaSettings> otherwise(FormulaSettings fallback)
        {
            Objects.requireNonNull(fallback, "fallback");
            List<MoleculeQuery> queries = List.copyOf(this.queries);
            List<FormulaSettings> choices = List.copyOf(this.choices);
            return unit ->
            {
                for (int index = 0; index < queries.size(); index++)
                {
                    if (unit.matches(queries.get(index)))
                    {
                        return choices.get(index);
                    }
                }
                return fallback;
            };
        }

        private Rules add(MoleculeQuery query, FormulaSettings settings)
        {
            queries.add(Objects.requireNonNull(query, "query"));
            choices.add(Objects.requireNonNull(settings, "settings"));
            return this;
        }
    }
}
