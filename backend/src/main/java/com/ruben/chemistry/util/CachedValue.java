package com.ruben.chemistry.util;

import java.util.function.Supplier;

/** Computes a value once, on first use, and caches it. */
public final class CachedValue<T> implements Supplier<T>
{
    private final Supplier<T> producer;
    private T value;
    private boolean computed;

    public CachedValue(Supplier<T> producer)
    {
        this.producer = producer;
    }

    @Override
    public synchronized T get()
    {
        if (!computed)
        {
            value = producer.get();
            computed = true;
        }
        return value;
    }
}
