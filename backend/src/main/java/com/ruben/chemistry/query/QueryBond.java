package com.ruben.chemistry.query;

/** A bond between two {@link QueryAtom} positions, matched by its {@link BondPredicate}. */
public record QueryBond(QueryAtom first, QueryAtom second, BondPredicate predicate)
{
    /** Whether this bond connects the two positions (by reference), in either order. */
    public boolean matches(QueryAtom first, QueryAtom second)
    {
        return (this.first == first && this.second == second) || (this.first == second && this.second == first);
    }

    /**
     * The endpoint other than {@code atom}, compared by reference.
     *
     * @throws IllegalArgumentException if {@code atom} is neither endpoint
     */
    public QueryAtom getOther(QueryAtom atom)
    {
        if (atom == first)
        {
            return second;
        }
        if (atom == second)
        {
            return first;
        }
        throw new IllegalArgumentException("Query atom is not part of this query bond: " + atom);
    }
}
