package com.ruben.chemistry.smarts;

import com.ruben.chemistry.query.Query;

/**
 * Resolves a recursive SMARTS primitive ({@code $(...)}) into the {@link Query} it denotes.
 * The cursor starts after the {@link TokenType#EXPRESSION_START} and the resolver consumes through {@link TokenType#EXPRESSION_END}.
 */
@FunctionalInterface
interface SubPatternResolver
{
    Query resolve(TokenCursor cursor);
}
