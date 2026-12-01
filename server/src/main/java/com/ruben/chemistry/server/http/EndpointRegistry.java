package com.ruben.chemistry.server.http;

@FunctionalInterface
public interface EndpointRegistry
{
    /**
     * Adds a route.
     *
     * @param path a path where a {@code :name} segment matches any one segment
     * @throws IllegalArgumentException if the path is malformed or that method and path are already registered
     */
    void register(HttpMethod method, String path, Handler handler);
}
