package com.ruben.chemistry.core;

/** Stands in for an atom's implicit hydrogen wherever a {@link NeighbourReference} is expected, as it has no {@link Bond}. */
public enum ImplicitHydrogen implements NeighbourReference
{
    INSTANCE
}
