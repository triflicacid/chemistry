package com.ruben.chemistry.core;

/** A slot ordering an atom's substituents: either a {@link Bond}, or {@link ImplicitHydrogen} for a hydrogen with none. */
public sealed interface NeighbourReference permits Bond, ImplicitHydrogen
{
}
