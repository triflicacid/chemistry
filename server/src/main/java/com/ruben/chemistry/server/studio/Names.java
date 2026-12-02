package com.ruben.chemistry.server.studio;

/** Generates unique names for atoms and bonds. */
final class Names
{
    private int atoms;
    private int bonds;

    Names(int atoms, int bonds)
    {
        this.atoms = atoms;
        this.bonds = bonds;
    }

    String nextAtom()
    {
        return "a" + (++atoms);
    }

    String nextBond()
    {
        return "b" + (++bonds);
    }
}
