package com.ruben.chemistry.server.ws;

import java.util.Optional;

/** A WebSocket frame's opcode (RFC 6455 section 5.2). */
public enum Opcode
{
    CONTINUATION(0x0, false),
    TEXT(0x1, false),
    BINARY(0x2, false),
    CLOSE(0x8, true),
    PING(0x9, true),
    PONG(0xA, true);

    private final int code;
    private final boolean control;

    Opcode(int code, boolean control)
    {
        this.code = code;
        this.control = control;
    }

    public static Optional<Opcode> of(int code)
    {
        for (Opcode opcode : values())
        {
            if (opcode.code == code)
            {
                return Optional.of(opcode);
            }
        }
        return Optional.empty();
    }

    public int code()
    {
        return code;
    }

    /** Control frames are never fragmented and may interleave a fragmented message. */
    public boolean isControl()
    {
        return control;
    }
}
