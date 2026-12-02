package com.ruben.chemistry.util;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Factories for a {@link Set} that compares elements by reference identity. */
public final class IdentitySet
{
    private IdentitySet()
    {
    }

    /** Creates an empty, mutable identity set. */
    public static <T> Set<T> of()
    {
        return Collections.newSetFromMap(new IdentityHashMap<>());
    }

    /** Copies the elements into an unmodifiable identity set. */
    public static <T> Set<T> copyOf(Collection<? extends T> elements)
    {
        Set<T> set = of();
        set.addAll(elements);
        return Collections.unmodifiableSet(set);
    }
}
