package com.ruben.chemistry.server.http;

@FunctionalInterface
public interface Handler
{
    void handle(Request request, ResponseContext responseContext) throws Exception;
}
