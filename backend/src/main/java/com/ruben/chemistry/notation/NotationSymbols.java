package com.ruben.chemistry.notation;

import com.ruben.chemistry.core.BondDirection;
import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.core.Elements;

import java.util.Set;

/** Utilities for atom and bond symbols. */
public final class NotationSymbols
{
    /** Organic-subset element symbols written as two characters. */
    private static final Set<String> TWO_CHAR_ORGANIC_ATOMS = Set.of("Cl", "Br");

    /** Organic-subset element symbols written as a single character. */
    private static final String SINGLE_CHAR_ORGANIC_ATOMS = "BCNOPSFI";

    /** The same elements written lower-case, denoting an aromatic atom. */
    private static final String AROMATIC_ORGANIC_ATOMS = "bcnops";

    /** Aromatic element symbols beyond the organic subset, recognised only inside brackets. */
    private static final Set<String> AROMATIC_TWO_CHAR_ELEMENTS = Set.of("se", "as", "te");

    private NotationSymbols()
    {
    }

    /** Returns whether a two-character organic-subset atom symbol, such as {@code Cl}, starts at the 0-based position. */
    public static boolean startsWithTwoCharOrganicAtom(String source, int position)
    {
        if (position + 2 > source.length())
        {
            return false;
        }
        return TWO_CHAR_ORGANIC_ATOMS.contains(source.substring(position, position + 2));
    }

    /**
     * Returns whether an atom may be written outside brackets.
     *
     * @param element the canonical element symbol, or {@code *}
     */
    public static boolean isOrganicSubset(String element, boolean aromatic)
    {
        if (element.equals("*"))
        {
            return true;
        }
        if (aromatic)
        {
            return element.length() == 1 && AROMATIC_ORGANIC_ATOMS.indexOf(Character.toLowerCase(element.charAt(0))) >= 0;
        }
        return TWO_CHAR_ORGANIC_ATOMS.contains(element) || (element.length() == 1 && SINGLE_CHAR_ORGANIC_ATOMS.indexOf(element.charAt(0)) >= 0);
    }

    /** Returns whether the character alone is an organic-subset atom symbol, aliphatic or aromatic. */
    public static boolean isSingleCharOrganicAtom(char ch)
    {
        return SINGLE_CHAR_ORGANIC_ATOMS.indexOf(ch) >= 0 || AROMATIC_ORGANIC_ATOMS.indexOf(ch) >= 0;
    }

    /**
     * Matches an element symbol at a 0-based position, preferring two characters.
     *
     * @return the matched length (1 or 2), or 0 if none
     */
    public static int elementSymbolLengthAt(String source, int position)
    {
        // two characters first, so Cl is never read as C followed by a stray l
        if (position + 2 <= source.length())
        {
            String twoChars = source.substring(position, position + 2);
            if (Elements.isSymbol(twoChars) || AROMATIC_TWO_CHAR_ELEMENTS.contains(twoChars))
            {
                return 2;
            }
        }

        char ch = source.charAt(position);
        if (Elements.isSymbol(String.valueOf(ch)) || AROMATIC_ORGANIC_ATOMS.indexOf(ch) >= 0)
        {
            return 1;
        }

        return 0;
    }

    /** Returns whether the character is a bond symbol. */
    public static boolean isBondSymbol(char ch)
    {
        return BondOrder.isSymbol(ch) || BondDirection.isSymbol(ch);
    }

    /** Returns whether an atom symbol as written denotes an aromatic atom. */
    public static boolean isAromaticSymbol(String symbol)
    {
        return !symbol.equals("*") && Character.isLowerCase(symbol.charAt(0));
    }

    /** Converts an atom symbol as written into its standard-case element symbol. */
    public static String canonicalElement(String symbol)
    {
        if (symbol.equals("*"))
        {
            return symbol;
        }
        return Character.toUpperCase(symbol.charAt(0)) + symbol.substring(1).toLowerCase();
    }
}
