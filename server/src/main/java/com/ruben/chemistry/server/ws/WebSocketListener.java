package com.ruben.chemistry.server.ws;

import java.io.IOException;

/**
 * Handles one WebSocket connection; a listener is created per connection and all its methods run on that connection's thread.
 */
public interface WebSocketListener
{
    /**
     * Called once after the handshake, before any message is read.
     *
     * @throws Exception to close the connection
     */
    default void onOpen(WebSocketContext context) throws Exception
    {
    }

    /**
     * Called for each complete text or binary message.
     *
     * @throws Exception to close the connection
     */
    default void onMessage(WebSocketMessage message, WebSocketContext context) throws Exception
    {
    }

    /**
     * Called once the connection has closed, however it closed; nothing can be sent any more.
     *
     * @param closeCode {@link CloseCode#ABNORMAL} if the connection was lost without a closing handshake
     * @param reason the peer's reason, empty if none
     */
    default void onClose(WebSocketContext context, CloseCode closeCode, String reason)
    {
    }

    /** Called when the listener or the connection failed; the connection then closes and {@link #onClose} follows. */
    default void onError(WebSocketContext context, Throwable failure)
    {
    }
}
