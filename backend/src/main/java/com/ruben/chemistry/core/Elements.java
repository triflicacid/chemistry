package com.ruben.chemistry.core;

import com.ruben.chemistry.util.CachedValue;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Utilities for elements.
 */
public final class Elements
{
    /** Every element symbol, in atomic number order. */
    private static final String[] ELEMENTS = {
        "H", "He", "Li", "Be", "B", "C", "N", "O", "F", "Ne",
        "Na", "Mg", "Al", "Si", "P", "S", "Cl", "Ar", "K", "Ca",
        "Sc", "Ti", "V", "Cr", "Mn", "Fe", "Co", "Ni", "Cu", "Zn",
        "Ga", "Ge", "As", "Se", "Br", "Kr", "Rb", "Sr", "Y", "Zr",
        "Nb", "Mo", "Tc", "Ru", "Rh", "Pd", "Ag", "Cd", "In", "Sn",
        "Sb", "Te", "I", "Xe", "Cs", "Ba", "La", "Ce", "Pr", "Nd",
        "Pm", "Sm", "Eu", "Gd", "Tb", "Dy", "Ho", "Er", "Tm", "Yb",
        "Lu", "Hf", "Ta", "W", "Re", "Os", "Ir", "Pt", "Au", "Hg",
        "Tl", "Pb", "Bi", "Po", "At", "Rn", "Fr", "Ra", "Ac", "Th",
        "Pa", "U", "Np", "Pu", "Am", "Cm", "Bk", "Cf", "Es", "Fm",
        "Md", "No", "Lr", "Rf", "Db", "Sg", "Bh", "Hs", "Mt", "Ds",
        "Rg", "Cn", "Nh", "Fl", "Mc", "Lv", "Ts", "Og"
    };

    /** Every element symbol, in the IUPAC element sequence. */
    private static final String[] IUPAC_ORDER = {
        "Og", "Rn", "Xe", "Kr", "Ar", "Ne", "He",
        "Fr", "Cs", "Rb", "K", "Na", "Li",
        "Ra", "Ba", "Sr", "Ca", "Mg", "Be",
        "Lr", "No", "Md", "Fm", "Es", "Cf", "Bk", "Cm", "Am", "Pu", "Np", "U", "Pa", "Th", "Ac",
        "Lu", "Yb", "Tm", "Er", "Ho", "Dy", "Tb", "Gd", "Eu", "Sm", "Pm", "Nd", "Pr", "Ce", "La",
        "Y", "Sc",
        "Rf", "Hf", "Zr", "Ti",
        "Db", "Ta", "Nb", "V",
        "Sg", "W", "Mo", "Cr",
        "Bh", "Re", "Tc", "Mn",
        "Hs", "Os", "Ru", "Fe",
        "Mt", "Ir", "Rh", "Co",
        "Ds", "Pt", "Pd", "Ni",
        "Rg", "Au", "Ag", "Cu",
        "Cn", "Hg", "Cd", "Zn",
        "Nh", "Tl", "In", "Ga", "Al", "B",
        "Fl", "Pb", "Sn", "Ge", "Si", "C",
        "Mc", "Bi", "Sb", "As", "P", "N",
        "H",
        "Lv", "Po", "Te", "Se", "S", "O",
        "Ts", "At", "I", "Br", "Cl", "F"
    };

    private static final Supplier<Map<String, Integer>> ATOMIC_NUMBER_BY_SYMBOL = new CachedValue<>(Elements::buildAtomicNumberLookup);

    private static final Supplier<Map<String, Integer>> IUPAC_ORDER_BY_SYMBOL = new CachedValue<>(Elements::buildIupacOrderLookup);

    private Elements()
    {
    }

    /**
     * Returns the element symbol for an atomic number.
     *
     * @throws IllegalArgumentException if the atomic number has no known element
     */
    public static String symbolOf(int atomicNumber)
    {
        if (atomicNumber < 1 || atomicNumber > ELEMENTS.length)
        {
            throw new IllegalArgumentException("No known element has atomic number " + atomicNumber);
        }
        return ELEMENTS[atomicNumber - 1];
    }

    /**
     * Returns the atomic number for an element symbol.
     *
     * @throws IllegalArgumentException if the symbol is not a standard periodic table symbol
     */
    public static int atomicNumberOf(String symbol)
    {
        Integer atomicNumber = ATOMIC_NUMBER_BY_SYMBOL.get().get(symbol);
        if (atomicNumber == null)
        {
            throw new IllegalArgumentException("Unknown element symbol: " + symbol);
        }
        return atomicNumber;
    }

    public static boolean isSymbol(String symbol)
    {
        return ATOMIC_NUMBER_BY_SYMBOL.get().containsKey(symbol);
    }

    /**
     * Returns an element's place in the IUPAC element sequence, from 0 to 117, the lower place being cited first.
     *
     * @throws IllegalArgumentException if the symbol is not a standard periodic table symbol
     */
    public static int iupacOrderOf(String symbol)
    {
        Integer order = IUPAC_ORDER_BY_SYMBOL.get().get(symbol);
        if (order == null)
        {
            throw new IllegalArgumentException("Unknown element symbol: " + symbol);
        }
        return order;
    }

    private static Map<String, Integer> buildAtomicNumberLookup()
    {
        Map<String, Integer> lookup = new HashMap<>();
        for (int i = 0; i < ELEMENTS.length; i++)
        {
            lookup.put(ELEMENTS[i], i + 1);
        }
        return Map.copyOf(lookup);
    }

    private static Map<String, Integer> buildIupacOrderLookup()
    {
        Map<String, Integer> lookup = new HashMap<>();
        for (int i = 0; i < IUPAC_ORDER.length; i++)
        {
            lookup.put(IUPAC_ORDER[i], i);
        }
        return Map.copyOf(lookup);
    }

    /** Returns the periodic table period, or 0 if the atomic number is 0 (unknown). */
    public static int periodOf(int atomicNumber)
    {
        if (atomicNumber < 1)
        {
            return 0;
        }
        int[] ends = {2, 10, 18, 36, 54, 86, 118};
        for (int period = 0; period < ends.length; period++)
        {
            if (atomicNumber <= ends[period])
            {
                return period + 1;
            }
        }
        return ends.length;
    }

    /**
     * Returns the valence electrons of a main-group element.
     *
     * @return -1 for the transition, lanthanide, actinide and unknown elements, which have no one such count
     */
    public static int valenceElectronsOf(int atomicNumber)
    {
        if (atomicNumber < 1)
        {
            return -1;
        }
        if (atomicNumber <= 2)
        {
            return atomicNumber;
        }
        // each period's first two elements are its s block and its last six are its p block
        int[][] blocks = {{3, 10}, {11, 18}, {19, 36}, {37, 54}, {55, 86}, {87, 118}};
        for (int[] block : blocks)
        {
            if (atomicNumber < block[0] || atomicNumber > block[1])
            {
                continue;
            }
            int offset = atomicNumber - block[0];
            if (offset < 2)
            {
                return offset + 1;
            }
            int width = block[1] - block[0] + 1;
            // the final six elements of the period are its p block
            int fromEnd = width - 1 - offset;
            return fromEnd < 6 ? 8 - fromEnd : -1;
        }
        return -1;
    }
}
