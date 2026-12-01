package com.ruben.chemistry.server.ws;

import com.ruben.chemistry.server.http.PathPattern;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Routes WebSocket connections to {@link WebSocketListener}s by path. */
final class SocketManager implements SocketRegistry
{
    private final List<Route> routes = new ArrayList<>();

    /** Registers the routes of every given endpoint. */
    SocketManager registerAll(Iterable<? extends SocketEndpoint> endpoints)
    {
        for (SocketEndpoint endpoint : endpoints)
        {
            endpoint.registerHandlers(this);
        }
        return this;
    }

    @Override
    public void register(String path, SocketListenerFactory listeners)
    {
        PathPattern pattern = PathPattern.compile(path);

        for (Route existing : routes)
        {
            if (existing.pattern.sameShape(pattern))
            {
                throw new IllegalArgumentException(path + " is already registered");
            }
        }

        routes.add(new Route(pattern, listeners));
    }

    /** Returns the route that answers the path, or {@code null} if none matches. */
    Match match(String path)
    {
        List<String> segments = PathPattern.segments(path);

        for (Route route : routes)
        {
            Map<String, String> parameters = route.pattern.match(segments);
            if (parameters != null)
            {
                return new Match(route.listeners.create(), parameters);
            }
        }
        return null;
    }

    List<String> paths()
    {
        return routes.stream().map(route -> route.pattern.toString()).toList();
    }

    /** A matched route, with the listener made for one connection. */
    record Match(WebSocketListener listener, Map<String, String> pathParameters)
    {
    }

    private record Route(PathPattern pattern, SocketListenerFactory listeners)
    {
    }
}
