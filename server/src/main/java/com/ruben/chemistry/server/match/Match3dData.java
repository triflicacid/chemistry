package com.ruben.chemistry.server.match;

import java.util.List;

/**
 * Where a SMARTS pattern matches a molecule, numbered as the {@code data-atom} and {@code data-bond} of a drawing.
 *
 * @param shown how many matches are in {@code matches}
 * @param dim how much everything outside a match is faded, from 0 to 1
 * @param matches the matches shown; empty if none
 */
public record Match3dData(boolean merged, int total, int shown, double dim, boolean recolour, boolean labels, List<Highlight> matches)
{
    /**
     * @param colour hex colour of the match
     * @param atomLabels labels of the atoms, when labels are wanted
     * @param bondLabels labels of the bonds, when labels are wanted
     * @param smiles the SMILES of the fragment the match covers, or null if it cannot be written
     */
    public record Highlight(String colour, List<Integer> atoms, List<Integer> bonds, List<Label> atomLabels, List<Label> bondLabels, String smiles)
    {
    }

    public record Label(int index, String text)
    {
    }
}
