package com.ruben.chemistry.server.http;

import com.ruben.chemistry.server.json.JsonWriter;

import java.io.IOException;
import java.util.Map;

/** The response to an HTTP request. */
public interface ResponseContext
{
    /** Sets a response header. */
    ResponseContext header(String name, String value);

    /** Answers with a status and no body. */
    void respond(int code) throws IOException;

    /** Answers 200 with a body; a {@link String} is sent as text, anything else as JSON via {@link JsonWriter}. */
    void respond(Object body) throws IOException;

    /** Answers with a status and a body, sent as in {@link #respond(Object)}. */
    void respond(int code, Object body) throws IOException;

    /**
     * Answers with a status and a body of any media type.
     *
     * @param body the text, sent as UTF-8
     */
    void respond(int code, String contentType, String body) throws IOException;

    /** Answers with {@code {"error": {"code": ..., "message": ...}}}. */
    void error(int status, String code, String message) throws IOException;
}
