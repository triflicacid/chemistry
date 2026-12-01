package com.ruben.chemistry.server.http;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A route's path, as segments matched against a request path; a {@code :name} segment matches any one segment. */
public final class PathPattern
{
    private final List<String> segments;

    private PathPattern(List<String> segments)
    {
        this.segments = Collections.unmodifiableList(segments);
    }

    /**
     * Compiles a route such as {@code /api/molecules/:id}.
     *
     * @throws IllegalArgumentException if the path does not start with {@code /}, or a {@code :} segment has no name
     */
    public static PathPattern compile(String path)
    {
        if (!path.startsWith("/"))
        {
            throw new IllegalArgumentException("A route must start with '/', but was '" + path + "'");
        }

        List<String> segments = segments(path);
        for (String segment : segments)
        {
            if (segment.equals(":"))
            {
                throw new IllegalArgumentException("A path parameter needs a name, in '" + path + "'");
            }
        }

        return new PathPattern(segments);
    }

    /** Splits a path into its non-empty segments. */
    public static List<String> segments(String path)
    {
        List<String> segments = new ArrayList<>();
        for (String segment : path.split("/"))
        {
            if (!segment.isEmpty())
            {
                segments.add(segment);
            }
        }
        return segments;
    }

    /**
     * Matches request path segments, as split by {@link #segments(String)}.
     *
     * @return the captured {@code :name} segments, or {@code null} if the path does not match
     */
    public Map<String, String> match(List<String> given)
    {
        if (given.size() != segments.size())
        {
            return null;
        }

        Map<String, String> parameters = new LinkedHashMap<>();
        for (int i = 0; i < segments.size(); i++)
        {
            String expected = segments.get(i);
            String actual = given.get(i);

            if (expected.startsWith(":"))
            {
                parameters.put(expected.substring(1), actual);
            }
            else if (!expected.equals(actual))
            {
                return null;
            }
        }
        return parameters;
    }

    /** Whether both patterns match the same paths; parameter names are ignored. */
    public boolean sameShape(PathPattern other)
    {
        if (other.segments.size() != segments.size())
        {
            return false;
        }

        for (int i = 0; i < segments.size(); i++)
        {
            String mine = segments.get(i);
            String theirs = other.segments.get(i);
            boolean mineVariable = mine.startsWith(":");

            if (mineVariable != theirs.startsWith(":") || (!mineVariable && !mine.equals(theirs)))
            {
                return false;
            }
        }
        return true;
    }

    public List<String> segments()
    {
        return segments;
    }

    @Override
    public String toString()
    {
        return "/" + String.join("/", segments);
    }
}
