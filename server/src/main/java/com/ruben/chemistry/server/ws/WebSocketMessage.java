package com.ruben.chemistry.server.ws;

import com.ruben.chemistry.server.json.Json;
import com.ruben.chemistry.server.json.JsonException;
import com.ruben.chemistry.server.json.JsonNames;
import com.ruben.chemistry.server.json.JsonParser;
import com.ruben.chemistry.server.json.RecordConverter;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

/** One complete message read from a WebSocket connection. */
public final class WebSocketMessage
{
    private final Opcode type;
    private final byte[] payload;
    private final String text;

    private Map<String, Object> json;
    private JsonException invalid;
    private boolean parsed;

    private WebSocketMessage(Opcode type, byte[] payload, String text)
    {
        this.type = type;
        this.payload = payload;
        this.text = text;
    }

    public static WebSocketMessage text(String text)
    {
        return new WebSocketMessage(Opcode.TEXT, text.getBytes(StandardCharsets.UTF_8), text);
    }

    public static WebSocketMessage binary(byte[] payload)
    {
        return new WebSocketMessage(Opcode.BINARY, payload, null);
    }

    public boolean isText()
    {
        return type == Opcode.TEXT;
    }

    public boolean isBinary()
    {
        return type == Opcode.BINARY;
    }

    /** @throws WebSocketException if this is a binary message */
    public String text()
    {
        if (text == null)
        {
            throw new WebSocketException(CloseCode.UNSUPPORTED_DATA, "This endpoint expects text messages, but a binary one arrived");
        }
        return text;
    }

    /** Returns the payload; for a text message, its UTF-8 encoding. */
    public byte[] bytes()
    {
        return payload;
    }

    /** Returns the payload size in bytes. */
    public int size()
    {
        return payload.length;
    }

    /** Whether this is a text message holding a JSON object. */
    public boolean isJson()
    {
        return text != null && parse() != null;
    }

    /** Returns the message as a JSON object, or empty if it is binary or not a JSON object. */
    public Optional<Map<String, Object>> asJson()
    {
        return text == null ? Optional.empty() : Optional.ofNullable(parse());
    }

    /** @throws WebSocketException if the message is binary or not a JSON object */
    public Map<String, Object> json()
    {
        Map<String, Object> body = text == null ? null : parse();
        if (body == null)
        {
            throw new WebSocketException(
                    CloseCode.INVALID_PAYLOAD,
                    text == null
                            ? "This endpoint expects JSON text messages, but a binary one arrived"
                            : "The message is not a valid JSON object: " + invalid.getMessage());
        }
        return body;
    }

    /**
     * Binds the JSON object to a record, reading {@code snake_case} keys into {@code camelCase} components.
     *
     * @throws WebSocketException if the message is not a JSON object or does not fit {@code type}
     * @see RecordConverter#bind
     */
    public <T extends Record> T as(Class<T> type)
    {
        try
        {
            return RecordConverter.bind(json(), type, JsonNames::of);
        }
        catch (JsonException mismatch)
        {
            throw new WebSocketException(CloseCode.POLICY_VIOLATION, mismatch.getMessage());
        }
    }

    /** Returns the value at the key path, as {@link Json#extractProperty} reads it; empty if absent or null. */
    public Optional<Object> value(String... path)
    {
        if (text == null || parse() == null)
        {
            return Optional.empty();
        }

        try
        {
            return Optional.ofNullable(Json.extractProperty(json, path));
        }
        catch (NoSuchElementException missing)
        {
            return Optional.empty();
        }
    }

    /** Returns the string at the key path, or empty if absent, null or of another type. */
    public Optional<String> string(String... path)
    {
        return value(path).filter(String.class::isInstance).map(String.class::cast);
    }

    /** Returns the number at the key path truncated to a whole number, or empty if absent, null or of another type. */
    public Optional<Long> integer(String... path)
    {
        return value(path).filter(Number.class::isInstance).map(found -> ((Number) found).longValue());
    }

    /** Returns the number at the key path, or empty if absent, null or of another type. */
    public Optional<Double> number(String... path)
    {
        return value(path).filter(Number.class::isInstance).map(found -> ((Number) found).doubleValue());
    }

    /** Returns the boolean at the key path, or empty if absent, null or of another type. */
    public Optional<Boolean> bool(String... path)
    {
        return value(path).filter(Boolean.class::isInstance).map(Boolean.class::cast);
    }

    /** Returns the object at the key path, or empty if absent, null or of another type. */
    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> object(String... path)
    {
        return value(path).filter(Map.class::isInstance).map(found -> (Map<String, Object>) found);
    }

    /** Returns the array at the key path, or empty if absent, null or of another type. */
    @SuppressWarnings("unchecked")
    public Optional<List<Object>> array(String... path)
    {
        return value(path).filter(List.class::isInstance).map(found -> (List<Object>) found);
    }

    /** @throws WebSocketException if absent, null or not a string */
    public String requireString(String... path)
    {
        return string(path).orElseThrow(() -> missing("a string", path));
    }

    /** @throws WebSocketException if absent, null or not a number */
    public long requireInteger(String... path)
    {
        return integer(path).orElseThrow(() -> missing("a whole number", path));
    }

    /** @throws WebSocketException if absent, null or not a number */
    public double requireNumber(String... path)
    {
        return number(path).orElseThrow(() -> missing("a number", path));
    }

    /** @throws WebSocketException if absent, null or not a boolean */
    public boolean requireBool(String... path)
    {
        return bool(path).orElseThrow(() -> missing("a boolean", path));
    }

    /** @throws WebSocketException if absent, null or not an object */
    public Map<String, Object> requireObject(String... path)
    {
        return object(path).orElseThrow(() -> missing("an object", path));
    }

    /** @throws WebSocketException if absent, null or not an array */
    public List<Object> requireArray(String... path)
    {
        return array(path).orElseThrow(() -> missing("an array", path));
    }

    @Override
    public String toString()
    {
        return "WebSocketMessage[" + (isText() ? "text" : "binary") + " " + payload.length + "B]";
    }

    /** Parses the text once, returning {@code null} if it is not a JSON object. */
    private Map<String, Object> parse()
    {
        if (!parsed)
        {
            parsed = true;
            try
            {
                json = JsonParser.parse(text);
            }
            catch (JsonException notJson)
            {
                invalid = notJson;
            }
        }
        return json;
    }

    private WebSocketException missing(String expected, String[] path)
    {
        return new WebSocketException(
                CloseCode.POLICY_VIOLATION,
                "The message needs " + expected + " at '" + String.join(".", path) + "'");
    }
}
