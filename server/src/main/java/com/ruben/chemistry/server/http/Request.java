package com.ruben.chemistry.server.http;

import com.ruben.chemistry.server.json.JsonException;
import com.ruben.chemistry.server.json.JsonNames;
import com.ruben.chemistry.server.json.RecordConverter;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

public final class Request
{
    private final HttpMethod method;
    private final String path;
    private final Map<String, String> pathParameters;
    private final Map<String, String> query;
    private final Map<String, List<String>> queryValues;
    private final Map<String, List<String>> headers;
    private final Map<String, Object> body;
    private final boolean hasBody;

    Request(
            HttpMethod method,
            String path,
            Map<String, String> pathParameters,
            Map<String, List<String>> queryValues,
            Map<String, List<String>> headers,
            Map<String, Object> body)
    {
        this.method = method;
        this.path = path;
        this.pathParameters = Collections.unmodifiableMap(pathParameters);
        Map<String, String> first = new LinkedHashMap<>();
        Map<String, List<String>> all = new LinkedHashMap<>();
        queryValues.forEach((name, values) ->
        {
            first.put(name, values.getFirst());
            all.put(name, List.copyOf(values));
        });
        this.query = Collections.unmodifiableMap(first);
        this.queryValues = Collections.unmodifiableMap(all);
        this.headers = caseInsensitive(headers);
        this.hasBody = body != null;
        this.body = body;
    }

    private static Map<String, List<String>> caseInsensitive(Map<String, List<String>> headers)
    {
        Map<String, List<String>> copy = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.forEach((name, values) -> copy.put(name, List.copyOf(values)));
        return Collections.unmodifiableMap(copy);
    }

    public HttpMethod method()
    {
        return method;
    }

    public String path()
    {
        return path;
    }

    public Map<String, String> pathParameters()
    {
        return pathParameters;
    }

    /** @throws IllegalArgumentException if the route has no such segment */
    public String pathParameter(String name)
    {
        String value = pathParameters.get(name);
        if (value == null)
        {
            throw new IllegalArgumentException("The route has no path parameter '" + name + "'");
        }
        return value;
    }

    /** Returns the first value of each query parameter ({@code ?x=y&z=1}). */
    public Map<String, String> query()
    {
        return query;
    }

    public Optional<String> queryParameter(String name)
    {
        return Optional.ofNullable(query.get(name));
    }

    /** Returns every value of a repeated query parameter ({@code ?x=a&x=b}), in order. */
    public List<String> queryParameters(String name)
    {
        return queryValues.getOrDefault(name, List.of());
    }

    /** Returns the headers, looked up case-insensitively. */
    public Map<String, List<String>> headers()
    {
        return headers;
    }

    /** Returns the first value of a header, looked up case-insensitively. */
    public Optional<String> header(String name)
    {
        List<String> values = headers.get(name);
        return values == null || values.isEmpty() ? Optional.empty() : Optional.of(values.getFirst());
    }

    public boolean hasBody()
    {
        return hasBody;
    }

    /** Returns the body parsed as a JSON object, or empty if there was none. */
    public Optional<Map<String, Object>> body()
    {
        return Optional.ofNullable(body);
    }

    /**
     * Binds the body to a record.
     *
     * @throws HttpException 400 if there is no body or it does not fit {@code type}
     * @see RecordConverter#bind
     */
    public <T extends Record> T body(Class<T> type)
    {
        try
        {
            return RecordConverter.bind(requireBody(), type, JsonNames::of);
        }
        catch (JsonException invalid)
        {
            throw new HttpException(400, "INVALID_BODY", invalid.getMessage());
        }
    }

    /** @throws HttpException 400 if there is no body */
    public Map<String, Object> requireBody()
    {
        if (body == null)
        {
            throw new HttpException(400, "MISSING_BODY", "Expected a JSON object in the request body");
        }
        return body;
    }
}
