package com.ruben.chemistry.notation;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.util.Span;

import java.util.List;
import java.util.Map;

/**
 * A molecule as written, with where each atom and bond appears in it.
 *
 * @param bondSpans one span per bond end that wrote a symbol, empty for a bond written with none
 */
public record Notation(String smiles, Map<Atom, Span> atomSpans, Map<Bond, List<Span>> bondSpans)
{
    /** Returns the bond's symbols in written order, without ring-closure digits, empty where an end wrote none. */
    public List<String> symbolsOf(Bond bond)
    {
        return bondSpans.getOrDefault(bond, List.of()).stream()
            .map(this::symbolAt)
            .toList();
    }

    /** Returns the bond symbol at the span, without ring-closure digits. */
    private String symbolAt(Span span)
    {
        String written = smiles.substring(span.start(), span.end());
        int symbol = 0;
        while (symbol < written.length() && !Character.isDigit(written.charAt(symbol)) && written.charAt(symbol) != '%')
        {
            symbol++;
        }
        return written.substring(0, symbol);
    }
}
