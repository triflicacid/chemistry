package com.ruben.chemistry.core;

/** The as-written direction of a single bond flanking a double bond. */
public enum BondDirection
{
    /** {@code /}. */
    SLASH('/'),

    /** {@code \}. */
    BACKSLASH('\\');

    private final char symbol;

    BondDirection(char symbol)
    {
        this.symbol = symbol;
    }

    /** Returns the opposite direction. */
    public BondDirection flip()
    {
        return this == SLASH ? BACKSLASH : SLASH;
    }

    public char symbol()
    {
        return symbol;
    }

    public static boolean isSymbol(char symbol)
    {
        return symbol == '/' || symbol == '\\';
    }

    /**
     * Returns the direction a symbol denotes.
     *
     * @throws IllegalArgumentException if {@code symbol} is not {@code /} or {@code \}
     */
    public static BondDirection fromSymbol(char symbol)
    {
        return switch (symbol)
        {
            case '/' -> SLASH;
            case '\\' -> BACKSLASH;
            default -> throw new IllegalArgumentException("Unrecognised bond direction symbol '" + symbol + "'");
        };
    }
}
