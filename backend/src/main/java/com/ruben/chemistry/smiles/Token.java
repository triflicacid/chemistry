package com.ruben.chemistry.smiles;

/** A single lexical token produced by {@link Lexer}. */
public record Token(TokenType type, String text, int position)
{
}
