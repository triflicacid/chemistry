package com.ruben.chemistry.core;

/**
 * The order of a {@link Bond}.
 */
public enum BondOrder
{
    /** {@code -} */
    SINGLE('-'),

    /** {@code =} */
    DOUBLE('='),

    /** {@code #} */
    TRIPLE('#'),

    /** {@code $} */
    QUADRUPLE('$'),

    /** {@code :} a bond within an aromatic ring, with no one order of its own */
    AROMATIC(':');

    private final char symbol;

    BondOrder(char symbol)
    {
        this.symbol = symbol;
    }

    public char symbol()
    {
        return symbol;
    }

    /**
     * Returns the order a SMILES bond symbol denotes.
     *
     * @throws IllegalArgumentException if {@code symbol} is not one of {@code - = # $ :}
     */
    public static BondOrder fromSymbol(char symbol)
    {
        for (BondOrder order : values())
        {
            if (order.symbol == symbol)
            {
                return order;
            }
        }
        throw new IllegalArgumentException("Unrecognised bond symbol '" + symbol + "'");
    }

    public static boolean isSymbol(char symbol)
    {
        for (BondOrder order : values())
        {
            if (order.symbol == symbol)
            {
                return true;
            }
        }
        return false;
    }

    /** Returns {@link #AROMATIC} if both atoms are aromatic, otherwise {@link #SINGLE}. */
    public static BondOrder inferredBetween(Atom first, Atom second)
    {
        return first.aromatic() && second.aromatic() ? AROMATIC : SINGLE;
    }
}
