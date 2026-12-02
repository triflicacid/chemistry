package com.ruben.chemistry.query;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.Molecule;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Short, deterministic labels for the atoms and bonds a {@link Match} covers.
 * Atoms are labelled by element and a per-element count (Cl1, Cl2, C1), bonds by "#" and a count (#1, #2).
 */
public record MatchLabels(Map<Atom, String> atoms, Map<Bond, String> bonds)
{
    /** Labels the atoms and bonds covered by {@code match}. */
    public static MatchLabels of(Match match, Molecule molecule)
    {
        Set<Atom> matched = match.atoms();

        Map<Atom, String> atomLabels = new IdentityHashMap<>();
        Map<String, Integer> perElement = new HashMap<>();
        for (Atom atom : molecule.atoms())
        {
            if (matched.contains(atom))
            {
                atomLabels.put(atom, atom.element() + perElement.merge(atom.element(), 1, Integer::sum));
            }
        }

        Map<Bond, String> bondLabels = new IdentityHashMap<>();
        int count = 0;
        for (Bond bond : molecule.bonds())
        {
            if (matched.contains(bond.first()) && matched.contains(bond.second()))
            {
                bondLabels.put(bond, "#" + ++count);
            }
        }

        return new MatchLabels(atomLabels, bondLabels);
    }
}
