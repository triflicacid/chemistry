package com.ruben.chemistry.server.ws;

import com.ruben.chemistry.server.json.JsonWriter;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;

/** A WebSocket connection: what it was opened with, and how to send on it. */
public interface WebSocketContext
{
    /** Returns an identifier unique among the connections this server has served. */
    String id();

    String path();

    /** Returns the values of the route's {@code :name} segments. */
    Map<String, String> pathParameters();

    /** @throws IllegalArgumentException if the route has no such segment */
    String pathParameter(String name);

    Map<String, String> query();

    Optional<String> queryParameter(String name);

    /** Returns the first value of a header on the upgrade request, looked up case-insensitively. */
    Optional<String> header(String name);

    /** Returns per-connection state for an endpoint to use; safe to use from any thread. */
    Map<String, Object> attributes();

    /** Whether the connection can still send. */
    boolean isOpen();

    /**
     * Sends a text message.
     *
     * @throws IOException if the connection is closed or cannot be written
     */
    void send(String text) throws IOException;

    /**
     * Sends a value as a JSON text message; a {@link Map} or {@link Record} becomes an object, see {@link JsonWriter#write}.
     *
     * @throws IOException if the connection is closed or cannot be written
     */
    void sendJson(Object value) throws IOException;

    /**
     * Sends a binary message.
     *
     * @throws IOException if the connection is closed or cannot be written
     */
    void sendBinary(byte[] payload) throws IOException;

    /**
     * Sends {@code {"type": "error", "error": {"code": ..., "message": ...}}} and keeps the connection open.
     *
     * @throws IOException if the connection is closed or cannot be written
     */
    void error(String code, String message) throws IOException;

    /**
     * Like {@link #error(String, String)}, echoing the answered message's type and sequence so a client can match them.
     *
     * @param type echoed as {@code answering}; {@code null} if the message was unreadable
     * @param sequence echoed as {@code sequence}; {@code null} if the message had none
     * @throws IOException if the connection is closed or cannot be written
     */
    void error(String type, Long sequence, String code, String message) throws IOException;

    /**
     * Sends a ping.
     *
     * @param payload up to {@link Frame#MAX_CONTROL_PAYLOAD} bytes, echoed back in the pong
     * @throws IOException if the connection is closed or cannot be written
     * @throws IllegalArgumentException if the payload is too large for a control frame
     */
    void ping(byte[] payload) throws IOException;

    /** Closes the connection normally. */
    void close();

    /** Starts the closing handshake, then stops the connection; does nothing if already closed. */
    void close(CloseCode closeCode, String reason);
}
