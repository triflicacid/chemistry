package com.ruben.chemistry.server.http;

@FunctionalInterface
public interface Handler
{
    /** Answers one request. */
    void handle(Request request, ResponseContext responseContext) throws Exception;
}
