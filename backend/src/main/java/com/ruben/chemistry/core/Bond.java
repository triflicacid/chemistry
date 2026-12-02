package com.ruben.chemistry.core;

/** A bond between two atoms within a {@link Molecule}. */
public record Bond(Atom first, Atom second, BondOrder order) implements NeighbourReference
{
    /** Returns whether this bond connects the atoms in either order, compared by reference identity. */
    public boolean matches(Atom first, Atom second)
    {
        return (this.first == first && this.second == second) || (this.first == second && this.second == first);
    }

    /**
     * Returns the endpoint other than {@code atom}, compared by reference identity.
     *
     * @throws IllegalArgumentException if {@code atom} is neither endpoint
     */
    public Atom getOther(Atom atom)
    {
        if (atom == first)
        {
            return second;
        }
        if (atom == second)
        {
            return first;
        }
        throw new IllegalArgumentException("Atom is not part of this bond: " + atom);
    }
}
