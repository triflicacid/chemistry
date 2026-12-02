package com.ruben.chemistry.server.ws;

@FunctionalInterface
public interface SocketListenerFactory
{
    WebSocketListener create();
}
