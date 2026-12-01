package com.ruben.chemistry.server.ws;

import com.ruben.chemistry.server.json.JsonWriter;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;

/** A WebSocket connection: what it was opened with, and how to send on it. */
public interface WebSocketContext
{
    String id();

    String path();

    Map<String, String> pathParameters();

    /** @throws IllegalArgumentException if the route has no such segment */
    String pathParameter(String name);

    Map<String, String> query();

    Optional<String> queryParameter(String name);

    /** Looked up case-insensitively. */
    Optional<String> header(String name);

    /** Per-connection state, safe to use from any thread. */
    Map<String, Object> attributes();

    boolean isOpen();

    void send(String text) throws IOException;

    /** A {@link Map} or {@link Record} becomes an object, see {@link JsonWriter#write}. */
    void sendJson(Object value) throws IOException;

    void sendBinary(byte[] payload) throws IOException;

    /** Sends an error message and keeps the connection open. */
    void error(String code, String message) throws IOException;

    /** The {@code type} and {@code sequence} are echoed to the client; each may be {@code null}. */
    void error(String type, Long sequence, String code, String message) throws IOException;

    /** The payload is at most {@link Frame#MAX_CONTROL_PAYLOAD} bytes. */
    void ping(byte[] payload) throws IOException;

    void close();

    void close(CloseCode closeCode, String reason);
}
