package com.ruben.chemistry.charges;

import com.ruben.chemistry.space.Structure3D;

/** Assigns a partial charge to every site of a {@link Structure3D}. */
public interface PartialChargeModel
{
    String name();

    ChargeConvention convention();

    /**
     * Assigns a charge to every site.
     *
     * @param conformer index of the shape to assign charges for
     * @throws IllegalArgumentException if the model cannot assign charges to this structure
     */
    PartialCharges calculate(Structure3D structure, int conformer);
}
