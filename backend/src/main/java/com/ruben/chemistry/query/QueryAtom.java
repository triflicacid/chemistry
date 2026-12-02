package com.ruben.chemistry.query;

/** One atom position in a {@link Query}, matched by its {@link AtomPredicate}. */
public record QueryAtom(AtomPredicate predicate)
{
}
