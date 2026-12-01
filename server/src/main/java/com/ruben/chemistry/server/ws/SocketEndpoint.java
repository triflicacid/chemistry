package com.ruben.chemistry.server.ws;

/** A group of related WebSocket routes. */
public abstract class SocketEndpoint
{
    public abstract void registerHandlers(SocketRegistry registry);
}
