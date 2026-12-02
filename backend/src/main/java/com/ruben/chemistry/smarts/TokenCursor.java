package com.ruben.chemistry.smarts;

/** A source of tokens consumed one at a time, with bounded look-ahead. */
interface TokenCursor
{
    /**
     * Looks ahead without consuming.
     *
     * @param distance 0 for the next token, 1 for the one after
     * @return the token {@code distance} ahead, or EOF
     */
    Token peek(int distance);

    /** The next token, without consuming it. */
    default Token peek()
    {
        return peek(0);
    }

    /** The next token, consuming it. */
    Token next();

    /** Whether {@link #peek()} would return the end-of-source marker. */
    boolean isAtEnd();
}
