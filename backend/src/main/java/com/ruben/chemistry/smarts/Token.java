package com.ruben.chemistry.smarts;

/**
 * A single lexical token produced by {@link Lexer}.
 *
 * @param text the source text; a {@link TokenType#RING_BOND} {@code %nn} omits the {@code %}
 * @param position 0-based offset into the source
 */
public record Token(TokenType type, String text, int position)
{
}
