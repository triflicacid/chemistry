package com.ruben.chemistry.notation;

import java.util.ArrayList;
import java.util.List;

/** A lexer that produces tokens on demand with unbounded lookahead. */
public abstract class AbstractLexer<T>
{
    private final List<T> lookahead = new ArrayList<>();

    /** Consumes and returns the next token. */
    public T next()
    {
        ensureBuffered(1);
        return lookahead.removeFirst();
    }

    /** Returns the next token without consuming it. */
    public T peek()
    {
        return peek(0);
    }

    /**
     * Returns a token ahead without consuming anything.
     *
     * @param distance 0 for the next token, 1 for the one after it
     * @throws IllegalArgumentException if {@code distance} is negative
     */
    public T peek(int distance)
    {
        if (distance < 0)
        {
            throw new IllegalArgumentException("distance must be non-negative, was " + distance);
        }

        ensureBuffered(distance + 1);
        return lookahead.get(distance);
    }

    public boolean isAtEnd()
    {
        return isEof(peek());
    }

    /** Consumes every remaining token, ending with one end-of-source marker. */
    public List<T> tokenize()
    {
        List<T> tokens = new ArrayList<>();
        T token;
        do
        {
            token = next();
            tokens.add(token);
        }
        while (!isEof(token));

        return tokens;
    }

    /** Lexes into the lookahead buffer until it holds at least {@code count} tokens. */
    private void ensureBuffered(int count)
    {
        while (lookahead.size() < count)
        {
            lookahead.add(lexNext());
        }
    }

    /** Lexes the next token, or returns the end-of-source marker once the source is exhausted. */
    protected abstract T lexNext();

    /** Returns whether the token is the end-of-source marker. */
    protected abstract boolean isEof(T token);
}
