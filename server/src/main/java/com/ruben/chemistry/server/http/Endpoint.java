package com.ruben.chemistry.server.http;

/** A group of related routes. */
public abstract class Endpoint
{
    public abstract void registerHandlers(EndpointRegistry registry);
}
