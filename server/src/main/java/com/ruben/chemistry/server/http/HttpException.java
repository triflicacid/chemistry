package com.ruben.chemistry.server.http;

/** Stops handling a request with an error response. */
public final class HttpException extends RuntimeException
{
    private final int status;
    private final String code;

    /** @param code machine-readable reason, e.g. {@code INVALID_JSON} */
    public HttpException(int status, String code, String message)
    {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int status()
    {
        return status;
    }

    public String code()
    {
        return code;
    }
}
