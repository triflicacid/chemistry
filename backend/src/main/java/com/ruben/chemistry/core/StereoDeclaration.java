package com.ruben.chemistry.core;

import java.util.Optional;

/**
 * A molecule's stereochemical declarations, expressed using atom indices.
 * <p>
 * A descriptor only means something against an ordering, so each declaration records both,
 * and {@link Tetrahedral#parityAgainst} and {@link DoubleBond#configurationAgainst} re-express it against another.
 */
public sealed interface StereoDeclaration
{
    /** Stands in for an implicit hydrogen, which has no atom index of its own. */
    int IMPLICIT_HYDROGEN = -1;

    /**
     * A tetrahedral stereochemical declaration.
     *
     * @param parity relative to the order of {@code ligands}
     * @param ligands the four ligand atom indices, with an implicit hydrogen as {@link #IMPLICIT_HYDROGEN}
     */
    record Tetrahedral(int centre, Chirality parity, int... ligands) implements StereoDeclaration
    {
        public Tetrahedral
        {
            ligands = ligands.clone();
        }

        /**
         * Expresses the parity relative to the ligands ordered by ascending colour, with an implicit hydrogen first.
         *
         * @param colourOf the colour of each atom, by atom index
         * @return empty if two ligands share a colour, as their order is then undecided
         */
        public Optional<Chirality> parityAgainst(int[] colourOf)
        {
            int inversions = 0;
            for (int first = 0; first < ligands.length; first++)
            {
                for (int second = first + 1; second < ligands.length; second++)
                {
                    int byColour = Integer.compare(colourAt(ligands[first], colourOf), colourAt(ligands[second], colourOf));
                    // two ligands of one colour leave their order undecided
                    if (byColour == 0)
                    {
                        return Optional.empty();
                    }
                    if (byColour > 0)
                    {
                        inversions++;
                    }
                }
            }
            // an even number of swaps reaches the ascending order without disturbing the parity
            return Optional.of(inversions % 2 == 0 ? parity : parity.flip());
        }

        /** Returns where the ligand falls in its centre's ordering, an implicit hydrogen coming ahead of every colour. */
        private static int colourAt(int ligand, int[] colourOf)
        {
            return ligand == IMPLICIT_HYDROGEN ? IMPLICIT_HYDROGEN : colourOf[ligand];
        }
    }

    /**
     * A stereochemical declaration for a double bond.
     *
     * @param configuration relative to the two reference substituents
     */
    record DoubleBond(
        int firstAtom,
        int secondAtom,
        DoubleBondStereo configuration,
        int firstReference,
        int secondReference) implements StereoDeclaration
    {
        /** Expresses the configuration relative to another pair of reference substituents, which flips if exactly one end changes. */
        public DoubleBondStereo configurationAgainst(int first, int second)
        {
            // measuring from the other substituent at one end swaps the sides, and doing so at both swaps them back
            boolean flipped = (first != firstReference) ^ (second != secondReference);
            return flipped ? configuration.flip() : configuration;
        }

        /** Returns a key identifying the pair of atoms, whichever way round they are given. */
        public static long pairKey(int atom, int neighbour)
        {
            return ((long) Math.min(atom, neighbour) << Integer.SIZE) | Math.max(atom, neighbour);
        }
    }
}
