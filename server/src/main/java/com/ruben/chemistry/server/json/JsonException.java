package com.ruben.chemistry.server.json;

public final class JsonException extends IllegalArgumentException
{
    private final int offset;

    /** @param offset character offset, or -1 if there is none */
    public JsonException(String message, int offset)
    {
        super(offset < 0 ? message : message + " (at offset " + offset + ")");
        this.offset = offset;
    }

    public int offset()
    {
        return offset;
    }
}
