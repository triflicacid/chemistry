package com.ruben.chemistry.query;

import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.BondOrder;

/** Factory methods for common {@link BondPredicate}s. */
public final class BondPredicates
{
    private BondPredicates()
    {
    }

    /** Matches any bond (the SMARTS {@code ~} wildcard). */
    public static BondPredicate any()
    {
        return (molecule, bond) -> true;
    }

    /** Matches bonds of exactly that order. */
    public static BondPredicate order(BondOrder order)
    {
        return (molecule, bond) -> bond.order() == order;
    }

    /** Matches ring bonds (the SMARTS {@code @} primitive). */
    public static BondPredicate ringBond()
    {
        return (molecule, bond) -> molecule.ringBonds().contains(bond);
    }

    /** Matches non-ring bonds (the SMARTS {@code !@} primitive). */
    public static BondPredicate chainBond()
    {
        return (molecule, bond) -> !molecule.ringBonds().contains(bond);
    }

    /** Matches bonds with the same order as {@code template}. */
    public static BondPredicate exactly(Bond template)
    {
        return (molecule, bond) -> bond.order() == template.order();
    }
}
