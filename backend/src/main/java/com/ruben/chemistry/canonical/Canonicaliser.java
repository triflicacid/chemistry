package com.ruben.chemistry.canonical;

import com.ruben.chemistry.core.Molecule;

/** Describes a molecule by its structure alone, so isomorphic molecules get the same form. */
public interface Canonicaliser
{
    CanonicalForm canonicalise(Molecule molecule);
}
