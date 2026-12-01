package com.ruben.chemistry.server.http;

@FunctionalInterface
public interface EndpointRegistry
{
    void register(HttpMethod method, String path, Handler handler);
}
