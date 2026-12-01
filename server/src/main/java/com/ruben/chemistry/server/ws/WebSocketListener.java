package com.ruben.chemistry.server.ws;

import java.io.IOException;

/** Handles one connection; all methods run on the connection's thread. */
public interface WebSocketListener
{
    default void onOpen(WebSocketContext context) throws Exception
    {
    }

    default void onMessage(WebSocketMessage message, WebSocketContext context) throws Exception
    {
    }

    /** The {@code closeCode} is {@link CloseCode#ABNORMAL} if the connection was lost; {@code reason} is empty if none. */
    default void onClose(WebSocketContext context, CloseCode closeCode, String reason)
    {
    }

    /** The connection closes afterwards and {@link #onClose} follows. */
    default void onError(WebSocketContext context, Throwable failure)
    {
    }
}
