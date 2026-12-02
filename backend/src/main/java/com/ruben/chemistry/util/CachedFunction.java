package com.ruben.chemistry.util;

import java.util.HashMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;

/** Computes a value once per distinct argument and caches it. */
public final class CachedFunction<K, V> implements Function<K, V>
{
    private final Function<K, V> producer;
    private final Map<K, V> values;

    private CachedFunction(Function<K, V> producer, Map<K, V> values)
    {
        this.producer = producer;
        this.values = values;
    }

    /** Creates a cache that compares arguments by equality. */
    public static <K, V> CachedFunction<K, V> byValue(Function<K, V> producer)
    {
        return new CachedFunction<>(producer, new HashMap<>());
    }

    /** Creates a cache that compares arguments by reference identity. */
    public static <K, V> CachedFunction<K, V> byIdentity(Function<K, V> producer)
    {
        return new CachedFunction<>(producer, new IdentityHashMap<>());
    }

    /**
     * Returns the cached value for the key, computing it if absent.
     *
     * @throws NullPointerException if the producer returns {@code null}
     */
    @Override
    public V apply(K key)
    {
        V value = values.get(key);
        if (value != null)
        {
            return value;
        }

        // a producer that throws caches nothing
        value = producer.apply(key);
        if (value == null)
        {
            throw new NullPointerException("Producer returned no value for key: " + key);
        }
        values.put(key, value);
        return value;
    }
}
