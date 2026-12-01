package com.ruben.chemistry.server.ws;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Dispatches JSON messages to a handler by their {@code type}, answering anything else with an error. */
public abstract class TypedJsonSocketListener implements WebSocketListener
{
    private final Map<String, MessageHandler> handlers;

    protected TypedJsonSocketListener(Map<String, MessageHandler> handlers)
    {
        Objects.requireNonNull(handlers, "handlers");

        Map<String, MessageHandler> copy = new LinkedHashMap<>();
        handlers.forEach((type, handler) ->
        {
            if (type == null || type.isBlank())
            {
                throw new IllegalArgumentException("A message type cannot be blank");
            }

            copy.put(type, Objects.requireNonNull(handler, "handler"));
        });

        this.handlers = Map.copyOf(copy);
    }

    @Override
    public final void onMessage(WebSocketMessage message, WebSocketContext context) throws IOException
    {
        // answered, not fatal, so one bad message does not end the session
        Map<String, Object> body = message.asJson().orElse(null);
        if (body == null)
        {
            context.error(null, null, "INVALID_JSON", "Every message must be a JSON object");
            return;
        }

        Long sequence = sequence(body);

        String type = message.string("type").orElse("");
        if (type.isBlank())
        {
            context.error(null, sequence, "MISSING_TYPE", "Every message needs a 'type'");
            return;
        }

        if ("ping".equals(type))
        {
            context.sendJson(reply("pong", sequence));
            return;
        }

        if (!accepts(context, body, type, sequence))
        {
            return;
        }

        MessageHandler handler = handlers.get(type);
        if (handler == null)
        {
            context.error(type, sequence, "UNKNOWN_TYPE", "This server does not handle '" + type + "'");
            return;
        }

        handler.handle(context, body, sequence);
    }

    /** Accepts everything unless overridden; {@code sequence} may be {@code null}. */
    protected boolean accepts(WebSocketContext context, Map<String, Object> body, String type, Long sequence) throws IOException
    {
        return true;
    }

    /** The {@code sequence} may be {@code null}. */
    protected static Map<String, Object> reply(String type, Long sequence)
    {
        return sequence == null
                ? Map.of("type", type)
                : Map.of("type", type, "sequence", sequence);
    }

    /** Returns {@code null} if there is no whole-number sequence. */
    private static Long sequence(Map<String, Object> body)
    {
        Object value = body.get("sequence");

        if (!(value instanceof Number number))
        {
            return null;
        }

        try
        {
            return new BigDecimal(number.toString()).longValueExact();
        }
        catch (NumberFormatException | ArithmeticException invalid)
        {
            return null;
        }
    }

    @FunctionalInterface
    protected interface MessageHandler
    {
        /** The {@code sequence} may be {@code null}. */
        void handle(WebSocketContext context, Map<String, Object> body, Long sequence) throws IOException;
    }
}
