package com.ruben.chemistry.formula;

/** How a molecule's fragments are gathered into the units written either side of a {@code .} in a formula. */
public enum FragmentGrouping
{
    /** Writes the whole molecule as one formula, e.g. {@code CuH10SO9}. */
    NONE,

    /** Writes one counted unit per distinct fragment, e.g. {@code Cu2+.SO42-.5H2O}. */
    COMPONENTS,

    /** As {@link #COMPONENTS}, with the charged fragments combined into one uncharged unit, e.g. {@code CuSO4.5H2O}. */
    NEUTRAL_UNITS
}
