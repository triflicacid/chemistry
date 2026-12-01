package com.ruben.chemistry.server.json;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/** Reads values out of parsed JSON. */
public final class Json
{
    private Json()
    {
    }

    /**
     * Follows map keys and list indexes (as strings) into a parsed value; null if the last key is absent.
     *
     * @throws NoSuchElementException if the path does not exist
     */
    @SuppressWarnings("unchecked")
    public static <T> T extractProperty(Object object, String... path)
    {
        Object current = object;

        for (int i = 0; i < path.length; i++)
        {
            String step = path[i];
            boolean last = i == path.length - 1;

            if (current instanceof Map<?, ?> map)
            {
                if (!last && !map.containsKey(step))
                {
                    throw new NoSuchElementException("No key '" + step + "' at " + describe(path, i));
                }
                current = map.get(step);
            }
            else if (current instanceof List<?> list)
            {
                int index = indexOf(step, path, i);

                if (index >= list.size())
                {
                    if (last)
                    {
                        return null;
                    }
                    throw new NoSuchElementException("Index " + index + " is out of range (size " + list.size() + ") at " + describe(path, i));
                }
                current = list.get(index);
            }
            else
            {
                throw new NoSuchElementException(
                        "Cannot take step '" + step + "' into "
                                + (current == null ? "null" : current.getClass().getSimpleName())
                                + " at " + describe(path, i));
            }
        }

        return (T) current;
    }

    private static int indexOf(String step, String[] path, int at)
    {
        try
        {
            int index = Integer.parseInt(step);
            if (index >= 0)
            {
                return index;
            }
        }
        catch (NumberFormatException notANumber)
        {
            // reported below
        }

        throw new NoSuchElementException("'" + step + "' is not a valid list index at " + describe(path, at));
    }

    private static String describe(String[] path, int upTo)
    {
        return upTo == 0 ? "the root" : String.join(".", Arrays.copyOf(path, upTo));
    }
}
