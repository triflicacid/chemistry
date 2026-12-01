package com.ruben.chemistry.server.http;

import com.ruben.chemistry.server.json.JsonWriter;

import java.io.IOException;
import java.util.Map;

public interface ResponseContext
{
    ResponseContext header(String name, String value);

    void respond(int code) throws IOException;

    /** Answers 200; a {@link String} is sent as text, anything else as JSON via {@link JsonWriter}. */
    void respond(Object body) throws IOException;

    void respond(int code, Object body) throws IOException;

    /** The body is sent as UTF-8. */
    void respond(int code, String contentType, String body) throws IOException;

    /** Answers with {@code {"error": {"code": ..., "message": ...}}}. */
    void error(int status, String code, String message) throws IOException;
}
