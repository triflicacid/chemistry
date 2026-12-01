package com.ruben.chemistry.server.match;

import java.util.List;

/**
 * Where a SMARTS pattern matches, numbered as {@code data-atom} and {@code data-bond} in a drawing.
 *
 * @param dim fade of everything outside a match, from 0 to 1
 */
public record Match3dData(boolean merged, int total, int shown, double dim, boolean recolour, boolean labels, List<Highlight> matches)
{
    /** @param smiles the fragment the match covers, or null if it cannot be written */
    public record Highlight(String colour, List<Integer> atoms, List<Integer> bonds, List<Label> atomLabels, List<Label> bondLabels, String smiles)
    {
    }

    public record Label(int index, String text)
    {
    }
}
