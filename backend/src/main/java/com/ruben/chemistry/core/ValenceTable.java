package com.ruben.chemistry.core;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

/** The valences a main-group element can reach at a given charge, derived for every element unlike {@link Valences}. */
public final class ValenceTable
{
    /** The electrons a full outer shell holds, beyond the first period. */
    private static final int OCTET = 8;

    /** The electrons a full outer shell holds in the first period. */
    private static final int DUET = 2;

    /** The first period whose elements can take pairs beyond a full shell. */
    private static final int FIRST_EXPANDING_PERIOD = 3;

    /** The valence electrons an element needs before it can take pairs beyond a full shell. */
    private static final int EXPANDING_ELECTRONS = 4;

    /** How far either side of a written charge another one is looked for. */
    private static final int CHARGE_SEARCH = 4;

    private ValenceTable()
    {
    }

    /** Returns whether valences are known for the element, which they are for the main group alone. */
    public static boolean isKnownFor(String element)
    {
        return Elements.isSymbol(element) && Elements.valenceElectronsOf(Elements.atomicNumberOf(element)) >= 0;
    }

    /** Returns every valence an atom of the element can reach at the charge, ascending and unmodifiable. */
    public static List<Integer> allowedFor(String element, int charge)
    {
        if (!isKnownFor(element))
        {
            return List.of();
        }

        int atomicNumber = Elements.atomicNumberOf(element);
        int ownElectrons = Elements.valenceElectronsOf(atomicNumber);
        int electrons = ownElectrons - charge;
        int shell = Elements.periodOf(atomicNumber) == 1 ? DUET : OCTET;
        // a charge cannot take electrons an atom has not got, nor give it more than its shell holds
        if (electrons < 0 || electrons > shell)
        {
            return List.of();
        }

        int bonded = Math.min(electrons, shell - electrons);
        if (!expandsBeyondShell(atomicNumber))
        {
            return List.of(bonded);
        }

        // each pair beyond the shell is two more bonds, but a bond costs one electron, so bonds cap at the electrons held
        List<Integer> valences = new ArrayList<>();
        for (int valence = bonded; valence <= electrons; valence += 2)
        {
            valences.add(valence);
        }
        return List.copyOf(valences);
    }

    public static boolean allows(String element, int charge, int valence)
    {
        return allowedFor(element, charge).contains(valence);
    }

    public static OptionalInt largestAllowedFor(String element, int charge)
    {
        List<Integer> allowed = allowedFor(element, charge);
        return allowed.isEmpty() ? OptionalInt.empty() : OptionalInt.of(allowed.getLast());
    }

    /** Returns the nearest charge, other than the written one, at which the element reaches the valence. */
    public static OptionalInt nearestChargeReaching(String element, int valence, int written)
    {
        for (int distance = 1; distance <= CHARGE_SEARCH; distance++)
        {
            // a cation first, since leaving a charge off an onium is the commoner slip
            for (int charge : new int[] {written + distance, written - distance})
            {
                if (allows(element, charge, valence))
                {
                    return OptionalInt.of(charge);
                }
            }
        }
        return OptionalInt.empty();
    }

    private static boolean expandsBeyondShell(int atomicNumber)
    {
        return Elements.periodOf(atomicNumber) >= FIRST_EXPANDING_PERIOD
            && Elements.valenceElectronsOf(atomicNumber) >= EXPANDING_ELECTRONS;
    }
}
