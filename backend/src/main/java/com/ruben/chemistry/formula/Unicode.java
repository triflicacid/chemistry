package com.ruben.chemistry.formula;

/** Unicode utilities. */
final class Unicode
{
    /** Subscript digits 0 to 9. */
    private static final String SUBSCRIPTS = "₀₁₂₃₄₅₆₇₈₉";

    /** Superscript digits 0 to 9. */
    private static final String SUPERSCRIPTS = "⁰¹²³⁴⁵⁶⁷⁸⁹";

    /** Superscript plus. */
    static final char PLUS = '⁺';

    /** Superscript minus. */
    static final char MINUS = '⁻';

    /** A middle dot. */
    static final char MIDDLE_DOT = '·';

    private Unicode()
    {
    }

    /** Renders a number, zero or above, as subscript digits. */
    static String subscript(int number)
    {
        return render(number, SUBSCRIPTS);
    }

    /** Renders a number, zero or above, as superscript digits. */
    static String superscript(int number)
    {
        return render(number, SUPERSCRIPTS);
    }

    /**
     * Swaps each digit of a number for its counterpart in {@code digits}.
     *
     * @param digits the ten digit characters, in value order
     */
    private static String render(int number, String digits)
    {
        StringBuilder text = new StringBuilder();
        for (char digit : String.valueOf(number).toCharArray())
        {
            text.append(digits.charAt(digit - '0'));
        }
        return text.toString();
    }
}
