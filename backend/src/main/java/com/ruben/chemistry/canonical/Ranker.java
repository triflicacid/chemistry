package com.ruben.chemistry.canonical;

import com.ruben.chemistry.core.Molecule;

/**
 * Ranks a molecule's atoms independently of how the molecule was built.
 * <p>
 * Atoms get the same rank exactly when they are structurally equivalent, and ranks are dense, {@code 0..N-1}.
 */
public interface Ranker
{
    Ranking rank(Molecule molecule);
}
