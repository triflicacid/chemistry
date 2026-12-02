package com.ruben.chemistry.render;

/** How a {@link BondPlacement} leaves the plane of the page. */
public enum BondStyle
{
    /** Lying in the plane, drawn as a plain line. */
    PLAIN,

    /** Rising towards the viewer, drawn as a solid wedge. */
    WEDGE,

    /** Falling away from the viewer, drawn as a hashed wedge. */
    HASH;

    /** The style pointing the other way out of the plane, {@link #PLAIN} being its own opposite. */
    public BondStyle flip()
    {
        return switch (this)
        {
            case PLAIN -> PLAIN;
            case WEDGE -> HASH;
            case HASH -> WEDGE;
        };
    }

    /** Whether this style leaves the plane of the page. */
    public boolean isStereo()
    {
        return this != PLAIN;
    }
}
