package com.ruben.chemistry.canonical;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.util.CachedFunction;
import com.ruben.chemistry.util.Comparators;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Orders molecules by structure, comparing equal exactly when they are isomorphic, stereochemistry included.
 * <p>
 * Ties are broken in tiers: atom count, bond count, element counts, then {@link CanonicalForm}.
 * Only the last tier canonicalises, so the cheap ones settle most pairs first.
 */
public final class MoleculeComparator implements Comparator<Molecule>
{
    /** Orders element counts by element. */
    private static final Comparator<ElementCount> ELEMENT_COUNT_ORDER = Comparator
        .comparing(ElementCount::element)
        .thenComparingInt(ElementCount::count);

    /** Orders element count lists lexicographically. */
    private static final Comparator<List<ElementCount>> ELEMENT_COUNTS_ORDER = Comparators.lexicographically(ELEMENT_COUNT_ORDER);

    /** Caches each molecule's form, which never changes as molecules are immutable. */
    private final Function<Molecule, CanonicalForm> forms;

    public MoleculeComparator()
    {
        this(new CanonicalRanker());
    }

    public MoleculeComparator(Canonicaliser canonicaliser)
    {
        this.forms = CachedFunction.byIdentity(canonicaliser::canonicalise);
    }

    @Override
    public int compare(Molecule first, Molecule second)
    {
        // cheap checks first
        int atomCountDiff = Integer.compare(first.atomCount(), second.atomCount());
        if (atomCountDiff != 0)
        {
            return atomCountDiff;
        }
        int bondCountDiff = Integer.compare(first.bondCount(), second.bondCount());
        if (bondCountDiff != 0)
        {
            return bondCountDiff;
        }

        int elementsDiff = ELEMENT_COUNTS_ORDER.compare(elementCounts(first), elementCounts(second));
        if (elementsDiff != 0)
        {
            return elementsDiff;
        }

        return forms.apply(first).compareTo(forms.apply(second));
    }

    private static List<ElementCount> elementCounts(Molecule molecule)
    {
        Map<String, Integer> countByElement = new HashMap<>();
        for (Atom atom : molecule.atoms())
        {
            countByElement.merge(atom.element(), 1, Integer::sum);
        }

        return countByElement.entrySet().stream()
            .map(entry -> new ElementCount(entry.getKey(), entry.getValue()))
            .sorted(ELEMENT_COUNT_ORDER)
            .toList();
    }

    private record ElementCount(String element, int count)
    {
    }
}
