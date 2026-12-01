package com.ruben.chemistry.server.ws;

import java.util.Optional;

/** A WebSocket close status code (RFC 6455 section 7.4). */
public enum CloseCode
{
    NORMAL(1000),
    GOING_AWAY(1001),
    PROTOCOL_ERROR(1002),
    UNSUPPORTED_DATA(1003),
    /** Never sent on the wire. */
    NO_STATUS(1005),
    /** Never sent on the wire. */
    ABNORMAL(1006),
    INVALID_PAYLOAD(1007),
    POLICY_VIOLATION(1008),
    TOO_BIG(1009),
    INTERNAL_ERROR(1011);

    private final int code;

    CloseCode(int code)
    {
        this.code = code;
    }

    public static Optional<CloseCode> of(int code)
    {
        for (CloseCode close : values())
        {
            if (close.code == code)
            {
                return Optional.of(close);
            }
        }
        return Optional.empty();
    }

    public int code()
    {
        return code;
    }

    /** Whether the code may appear in a close frame. */
    public boolean isSendable()
    {
        return this != NO_STATUS && this != ABNORMAL;
    }
}
