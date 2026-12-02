package com.ruben.chemistry.validate;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/** Which {@link Rule}s a {@link MoleculeValidator} reports. */
public final class ValidationOptions
{
    private final Set<Rule> enabled;

    private ValidationOptions(Set<Rule> enabled)
    {
        this.enabled = enabled;
    }

    /** The rules that are on by default. */
    public static ValidationOptions defaults()
    {
        EnumSet<Rule> rules = EnumSet.noneOf(Rule.class);
        Arrays.stream(Rule.values()).filter(Rule::isEnabledByDefault).forEach(rules::add);
        return new ValidationOptions(rules);
    }

    /** Every rule, including those a caller has to opt into. */
    public static ValidationOptions all()
    {
        return new ValidationOptions(EnumSet.allOf(Rule.class));
    }

    /** Reports just the given rules. */
    public static ValidationOptions only(Rule... rules)
    {
        EnumSet<Rule> chosen = EnumSet.noneOf(Rule.class);
        chosen.addAll(Arrays.asList(rules));
        return new ValidationOptions(chosen);
    }

    /** These options with the given rules reported as well. */
    public ValidationOptions with(Rule... rules)
    {
        EnumSet<Rule> chosen = EnumSet.copyOf(enabled);
        chosen.addAll(Arrays.asList(rules));
        return new ValidationOptions(chosen);
    }

    /** These options with the given rules no longer reported. */
    public ValidationOptions without(Rule... rules)
    {
        EnumSet<Rule> chosen = EnumSet.copyOf(enabled);
        Arrays.asList(rules).forEach(chosen::remove);
        return new ValidationOptions(chosen);
    }

    public boolean reports(Rule rule)
    {
        return enabled.contains(rule);
    }

    /** Whether any of the rules is reported, i.e. whether a check for them is worth running. */
    public boolean reportsAnyOf(Set<Rule> rules)
    {
        return rules.stream().anyMatch(this::reports);
    }
}
