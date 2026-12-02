package com.ruben.chemistry.formula;

/** How a formula names an isotopically labelled nuclide. */
public enum IsotopeStyle
{
    /** The mass number prefixes every element, e.g. {@code [2H]} and {@code [13C]}. */
    MASS_NUMBER,

    /** As {@link #MASS_NUMBER}, but heavy hydrogen is {@code D} and {@code T}. */
    HYDROGEN_ALIASES
}
