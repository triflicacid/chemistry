package com.ruben.chemistry.server.ws;

@FunctionalInterface
public interface SocketRegistry
{
    /** Adds a route with a new listener per connection. */
    void register(String path, SocketListenerFactory listeners);
}
