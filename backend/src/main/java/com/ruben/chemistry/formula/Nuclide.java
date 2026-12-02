package com.ruben.chemistry.formula;

/** Nuclide symbols as written in a formula: an element symbol with an optional mass number, e.g. {@code "C"}, {@code "2H"}. */
final class Nuclide
{
    /** The element symbol standing for any element. */
    private static final String WILDCARD = "*";

    /** Conventional single-letter names for the heavy hydrogen isotopes, indexed by mass number. */
    private static final String[] HYDROGEN_ALIASES = {null, null, "D", "T"};

    private Nuclide()
    {
    }

    /**
     * Returns the nuclide's symbol.
     *
     * @param massNumber zero if the nuclide is unspecified
     */
    static String symbolOf(String element, int massNumber)
    {
        if (massNumber <= 0 || (element.equals("H") && massNumber == 1))
        {
            return element;
        }
        return massNumber + element;
    }

    static String elementOf(String symbol)
    {
        int digits = leadingDigits(symbol);
        return symbol.substring(digits);
    }

    /** Returns the symbol's mass number, or zero if it has none. */
    static int massNumberOf(String symbol)
    {
        int digits = leadingDigits(symbol);
        return digits == 0 ? 0 : Integer.parseInt(symbol.substring(0, digits));
    }

    /**
     * Writes a nuclide symbol for display, e.g. {@code [2H]}, {@code ²H} or {@code D}.
     *
     * @param unicode whether to write a mass number as superscript digits rather than bracketed plain ones
     */
    static String render(String symbol, boolean unicode, IsotopeStyle style)
    {
        int massNumber = massNumberOf(symbol);
        if (massNumber == 0)
        {
            return symbol;
        }

        String element = elementOf(symbol);
        if (style == IsotopeStyle.HYDROGEN_ALIASES
            && element.equals("H") && massNumber < HYDROGEN_ALIASES.length
            && HYDROGEN_ALIASES[massNumber] != null)
        {
            return HYDROGEN_ALIASES[massNumber];
        }
        return (unicode ? Unicode.superscript(massNumber) + element : "[" + massNumber + element + "]");
    }

    /** Returns whether the symbol stands for any element. */
    static boolean isWildcard(String symbol)
    {
        return symbol.equals(WILDCARD);
    }

    /** Returns how many leading characters of the symbol are its mass number. */
    private static int leadingDigits(String symbol)
    {
        int index = 0;
        while (index < symbol.length() && Character.isDigit(symbol.charAt(index)))
        {
            index++;
        }
        return index;
    }
}
