package com.ruben.chemistry.server.ws;

@FunctionalInterface
public interface SocketRegistry
{
    /**
     * Adds a route whose connections each get their own listener.
     *
     * @param path a path where a {@code :name} segment matches any one segment
     * @throws IllegalArgumentException if the path is malformed or already registered
     */
    void register(String path, SocketListenerFactory listeners);
}
