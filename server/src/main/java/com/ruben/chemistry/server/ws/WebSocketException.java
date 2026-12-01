package com.ruben.chemistry.server.ws;

/** Ends a WebSocket connection with a close code. */
public final class WebSocketException extends RuntimeException
{
    private final CloseCode closeCode;

    /** @param message sent to the peer as the close reason */
    public WebSocketException(CloseCode closeCode, String message)
    {
        super(message);
        this.closeCode = closeCode;
    }

    public CloseCode closeCode()
    {
        return closeCode;
    }
}
