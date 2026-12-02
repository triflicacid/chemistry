package com.ruben.chemistry.formula;

import com.ruben.chemistry.core.Elements;

/** The order a formula's elements are written in. */
public enum ElementOrder
{
    /** Organic: carbon, hydrogen, then the rest alphabetically. Inorganic: {@link Elements#iupacOrderOf}. */
    CONVENTIONAL,

    /** Organic: carbon, hydrogen, then the rest alphabetically. Inorganic: alphabetical, hydrogen included. */
    HILL
}
