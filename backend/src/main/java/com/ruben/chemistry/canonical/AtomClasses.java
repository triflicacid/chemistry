package com.ruben.chemistry.canonical;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.util.IdentityMap;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** An atom's class, shared by atoms that nothing in the molecule tells apart. */
public final class AtomClasses
{
    private final Map<Atom, Integer> classByAtom;

    private final int classes;

    AtomClasses(List<Atom> atoms, int[] classOf, int classes)
    {
        Map<Atom, Integer> byAtom = new IdentityHashMap<>();
        for (int atom = 0; atom < classOf.length; atom++)
        {
            byAtom.put(atoms.get(atom), classOf[atom]);
        }
        this.classByAtom = IdentityMap.copyOf(byAtom);
        this.classes = classes;
    }

    /** Returns the atom's class, looked up by reference identity. */
    public int classOf(Atom atom)
    {
        Integer atomClass = classByAtom.get(atom);
        if (atomClass == null)
        {
            throw new IllegalArgumentException("Atom was not part of the classified molecule: " + atom);
        }
        return atomClass;
    }

    /** Whether nothing in the molecule tells the two atoms apart. */
    public boolean areAlike(Atom first, Atom second)
    {
        return classOf(first) == classOf(second);
    }

    /** Returns how many classes there are, equal to the atom count when no two atoms are alike. */
    public int classCount()
    {
        return classes;
    }
}
