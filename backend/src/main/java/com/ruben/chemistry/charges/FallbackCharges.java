package com.ruben.chemistry.charges;

import com.ruben.chemistry.space.Structure3D;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Uses a primary charge model where it covers every element of a structure, otherwise gives each site its formal charge.
 * <p>
 * The choice is per structure, so charges from different methods are never mixed.
 * Fallback charges are labelled {@link ChargeConvention#FORMAL}.
 */
public final class FallbackCharges implements PartialChargeModel
{
    private final PartialChargeModel primary;
    private final Set<String> supportedElements;

    public FallbackCharges(PartialChargeModel primary, Set<String> supportedElements)
    {
        this.primary = Objects.requireNonNull(primary);
        this.supportedElements = Set.copyOf(supportedElements);
    }

    @Override
    public String name()
    {
        return primary.name() + "-or-neutral";
    }

    /** Returns the primary model's convention, which a fallback result overrides with {@link ChargeConvention#FORMAL}. */
    @Override
    public ChargeConvention convention()
    {
        return primary.convention();
    }

    /** Whether the primary model covers every element of the structure. */
    public boolean isSupported(Structure3D structure)
    {
        return structure.sites().stream().allMatch(site -> supportedElements.contains(site.element()));
    }

    @Override
    public PartialCharges calculate(Structure3D structure, int conformer)
    {
        if (isSupported(structure))
        {
            return primary.calculate(structure, conformer);
        }
        // TODO: replace the neutral fallback with Gasteiger or EEM charges for the elements they cover
        List<Double> formal = structure.sites().stream().map(site -> (double) site.charge()).toList();
        return new PartialCharges(ChargeConvention.FORMAL, formal);
    }
}
