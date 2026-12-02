package com.ruben.chemistry.formula;

/**
 * The text-level choices when rendering a molecular formula.
 *
 * @param unicode whether to write counts and charges as subscripts and superscripts
 */
public record FormulaStyle(boolean unicode, ElementOrder elementOrder, IsotopeStyle isotopeStyle)
{
    /** Plain digits, conventional element order and mass numbers on labelled nuclides. */
    public static final FormulaStyle PLAIN = new FormulaStyle(false, ElementOrder.CONVENTIONAL, IsotopeStyle.MASS_NUMBER);

    /** As {@link #PLAIN}, with counts and charges in Unicode. */
    public static final FormulaStyle UNICODE = new FormulaStyle(true, ElementOrder.CONVENTIONAL, IsotopeStyle.MASS_NUMBER);

    public FormulaStyle withUnicode(boolean unicode)
    {
        return new FormulaStyle(unicode, elementOrder, isotopeStyle);
    }

    public FormulaStyle withElementOrder(ElementOrder elementOrder)
    {
        return new FormulaStyle(unicode, elementOrder, isotopeStyle);
    }

    public FormulaStyle withIsotopeStyle(IsotopeStyle isotopeStyle)
    {
        return new FormulaStyle(unicode, elementOrder, isotopeStyle);
    }
}
