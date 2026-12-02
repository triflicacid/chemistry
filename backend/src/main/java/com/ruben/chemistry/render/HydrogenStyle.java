package com.ruben.chemistry.render;

/** How an atom's hydrogens are drawn. */
public enum HydrogenStyle
{
    /** Each hydrogen is an atom bonded to its parent. */
    SEPARATE,

    /** Hydrogens are gathered into the parent's label, e.g. {@code CH3}. */
    CONDENSED,

    /** Hydrogens are omitted. */
    NONE;

    /** Whether a hydrogen drawn this way is an atom in its own right. */
    public boolean isSeparate()
    {
        return this == SEPARATE;
    }

    /** Whether a hydrogen drawn this way is shown. */
    public boolean isShown()
    {
        return this != NONE;
    }
}
