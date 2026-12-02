package com.ruben.chemistry.validate.checks;

import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.Molecule;

import java.util.Comparator;
import java.util.Optional;

final class Rings
{
    /** The size reported for a bond on no ring, larger than any real ring. */
    static final int UNRINGED = Integer.MAX_VALUE;

    private Rings()
    {
    }

    /** The smallest ring holding the bond, or empty if it lies on none. */
    static Optional<Molecule> smallestHolding(Molecule molecule, Bond bond)
    {
        return molecule.rings().stream()
            .filter(ring -> holds(ring, bond))
            .min(Comparator.comparingInt(Molecule::atomCount));
    }

    /** The size of the smallest ring holding the bond, or {@link #UNRINGED} if it lies on none. */
    static int smallestSizeHolding(Molecule molecule, Bond bond)
    {
        return smallestHolding(molecule, bond).map(Molecule::atomCount).orElse(UNRINGED);
    }

    /** Whether the ring runs along the bond. */
    private static boolean holds(Molecule ring, Bond bond)
    {
        return ring.bonds().stream().anyMatch(member -> member.matches(bond.first(), bond.second()));
    }
}
