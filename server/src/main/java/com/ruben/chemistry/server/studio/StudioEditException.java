package com.ruben.chemistry.server.studio;

/** An edit a session refused, leaving the session as it was. */
public final class StudioEditException extends RuntimeException
{
    private final String code;

    /** @param code the protocol error code to report, such as {@code LOCKED} */
    public StudioEditException(String code, String message)
    {
        super(message);
        this.code = code;
    }

    public String code()
    {
        return code;
    }
}
