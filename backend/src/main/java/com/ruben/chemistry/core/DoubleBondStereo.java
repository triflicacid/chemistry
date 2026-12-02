package com.ruben.chemistry.core;

/** Whether a chosen reference substituent on each atom of a double bond lies on the same side or on opposite sides. */
public enum DoubleBondStereo
{
    /** The reference substituents lie on the same side of the double bond. */
    SAME_SIDE,

    /** The reference substituents lie on opposite sides of the double bond. */
    OPPOSITE_SIDE;

    /** Returns the opposite configuration, as swapping the reference substituent on one side gives. */
    public DoubleBondStereo flip()
    {
        return this == SAME_SIDE ? OPPOSITE_SIDE : SAME_SIDE;
    }
}
