package com.ruben.chemistry.core;

/** The tetrahedral parity of a stereocentre: the order its neighbours appear going around it, viewed from the first. */
public enum Chirality
{
    /** {@code @}: the remaining neighbours appear anticlockwise, viewed from the first. */
    ANTICLOCKWISE,

    /** {@code @@}: the remaining neighbours appear clockwise, viewed from the first. */
    CLOCKWISE;

    /** Returns the opposite parity, as swapping any two neighbours gives. */
    public Chirality flip()
    {
        return this == ANTICLOCKWISE ? CLOCKWISE : ANTICLOCKWISE;
    }

    public String symbol()
    {
        return this == ANTICLOCKWISE ? "@" : "@@";
    }

    /**
     * Returns the parity a SMILES symbol denotes.
     *
     * @throws IllegalArgumentException if {@code symbol} is not {@code @} or {@code @@}
     */
    public static Chirality fromSymbol(String symbol)
    {
        return switch (symbol)
        {
            case "@" -> ANTICLOCKWISE;
            case "@@" -> CLOCKWISE;
            default -> throw new IllegalArgumentException("Unrecognised chirality symbol '" + symbol + "'");
        };
    }
}
