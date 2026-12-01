package com.ruben.chemistry.server.http;

import java.util.Locale;
import java.util.Optional;

public enum HttpMethod
{
    GET,
    POST,
    PUT,
    PATCH,
    DELETE;

    /** Returns empty if this server does not route the method. */
    public static Optional<HttpMethod> of(String name)
    {
        try
        {
            return Optional.of(valueOf(name.toUpperCase(Locale.ROOT)));
        }
        catch (IllegalArgumentException unknown)
        {
            return Optional.empty();
        }
    }
}
