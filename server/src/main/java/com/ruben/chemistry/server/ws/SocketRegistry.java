package com.ruben.chemistry.server.ws;

@FunctionalInterface
public interface SocketRegistry
{
    /** Adds a route whose connections each get their own listener; a {@code :name} segment matches any one segment. */
    void register(String path, SocketListenerFactory listeners);
}
