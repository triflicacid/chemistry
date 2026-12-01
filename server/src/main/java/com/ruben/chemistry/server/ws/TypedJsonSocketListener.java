package com.ruben.chemistry.server.ws;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * A WebSocket listener for JSON messages carrying a {@code type}.
 * <p>
 * Each message must be a JSON object with a non-blank {@code type}; it is dispatched to the handler registered
 * for that type, with its optional {@code sequence}, and anything else is answered with an error.
 */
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
        // an unreadable message is answered, not fatal, so one bad message does not end the session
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

    /**
     * Decides whether a message goes on to its handler; accepts everything unless overridden.
     *
     * @param sequence the message's sequence number, or {@code null} if it had none
     */
    protected boolean accepts(WebSocketContext context, Map<String, Object> body, String type, Long sequence) throws IOException
    {
        return true;
    }

    /** Builds a reply envelope; {@code sequence} is {@code null} if the message answered had none. */
    protected static Map<String, Object> reply(String type, Long sequence)
    {
        return sequence == null
                ? Map.of("type", type)
                : Map.of("type", type, "sequence", sequence);
    }

    /** Returns the message's sequence number, or {@code null} if it has none that is a whole number. */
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

    /** Handles one registered message type. */
    @FunctionalInterface
    protected interface MessageHandler
    {
        /** @param sequence the message's sequence number, or {@code null} if it had none */
        void handle(WebSocketContext context, Map<String, Object> body, Long sequence) throws IOException;
    }
}
