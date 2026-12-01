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

    public String text()
    {
        if (text == null)
        {
            throw new WebSocketException(CloseCode.UNSUPPORTED_DATA, "This endpoint expects text messages, but a binary one arrived");
        }
        return text;
    }

    /** A text message's payload is its UTF-8 encoding. */
    public byte[] bytes()
    {
        return payload;
    }

    public int size()
    {
        return payload.length;
    }

    public boolean isJson()
    {
        return text != null && parse() != null;
    }

    public Optional<Map<String, Object>> asJson()
    {
        return text == null ? Optional.empty() : Optional.ofNullable(parse());
    }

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

    /** Reads {@code snake_case} keys into {@code camelCase} record components. */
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

    /** Empty if the path is absent or null. */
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

    /** The typed getters return empty if the path is absent, null or of another type. */
    public Optional<String> string(String... path)
    {
        return value(path).filter(String.class::isInstance).map(String.class::cast);
    }

    /** Truncates a fractional number. */
    public Optional<Long> integer(String... path)
    {
        return value(path).filter(Number.class::isInstance).map(found -> ((Number) found).longValue());
    }

    public Optional<Double> number(String... path)
    {
        return value(path).filter(Number.class::isInstance).map(found -> ((Number) found).doubleValue());
    }

    public Optional<Boolean> bool(String... path)
    {
        return value(path).filter(Boolean.class::isInstance).map(Boolean.class::cast);
    }

    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> object(String... path)
    {
        return value(path).filter(Map.class::isInstance).map(found -> (Map<String, Object>) found);
    }

    @SuppressWarnings("unchecked")
    public Optional<List<Object>> array(String... path)
    {
        return value(path).filter(List.class::isInstance).map(found -> (List<Object>) found);
    }

    /** The require* getters throw {@link WebSocketException} if the path is absent, null or of another type. */
    public String requireString(String... path)
    {
        return string(path).orElseThrow(() -> missing("a string", path));
    }

    public long requireInteger(String... path)
    {
        return integer(path).orElseThrow(() -> missing("a whole number", path));
    }

    public double requireNumber(String... path)
    {
        return number(path).orElseThrow(() -> missing("a number", path));
    }

    public boolean requireBool(String... path)
    {
        return bool(path).orElseThrow(() -> missing("a boolean", path));
    }

    public Map<String, Object> requireObject(String... path)
    {
        return object(path).orElseThrow(() -> missing("an object", path));
    }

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
