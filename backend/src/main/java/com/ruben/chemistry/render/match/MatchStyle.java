package com.ruben.chemistry.render.match;

import com.ruben.chemistry.render.Colour;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * How {@link MatchAnnotator} highlights a match.
 *
 * @param halo whether matched atoms and the bonds between them get a halo
 * @param recolour whether matched atoms are filled with their match's colour
 * @param dimRest the fade of everything outside the matches, from 0 (none) to 1 (invisible)
 * @param labels whether matches are labelled with {@link com.ruben.chemistry.query.MatchLabels}
 * @param palette colours for successive matches, cycling if there are more matches than colours
 * @param colourOverride a colour for every match instead of the palette
 */
public record MatchStyle(
    boolean halo,
    boolean recolour,
    double dimRest,
    boolean labels,
    List<Colour> palette,
    Optional<Colour> colourOverride)
{
    public MatchStyle
    {
        if (!(dimRest >= 0 && dimRest <= 1))
        {
            throw new IllegalArgumentException("The dimming must be between 0 and 1, but was " + dimRest);
        }
        if (palette.isEmpty())
        {
            throw new IllegalArgumentException("A match style needs at least one palette colour");
        }
    }

    /** A halo on matches, nothing dimmed, no automatic labels. */
    public static MatchStyle defaults()
    {
        return new MatchStyle(
            true,
            false,
            0,
            false,
            List.of(Colour.of("#ffd43b"), Colour.of("#74c0fc"), Colour.of("#8ce99a"), Colour.of("#ffa8a8"), Colour.of("#d0bfff")),
            Optional.empty());
    }

    public MatchStyle withHalo(boolean halo)
    {
        return new MatchStyle(halo, recolour, dimRest, labels, palette, colourOverride);
    }

    public MatchStyle withRecolour(boolean recolour)
    {
        return new MatchStyle(halo, recolour, dimRest, labels, palette, colourOverride);
    }

    public MatchStyle withDimRest(double dimRest)
    {
        return new MatchStyle(halo, recolour, dimRest, labels, palette, colourOverride);
    }

    public MatchStyle withLabels(boolean labels)
    {
        return new MatchStyle(halo, recolour, dimRest, labels, palette, colourOverride);
    }

    public MatchStyle withPalette(List<Colour> palette)
    {
        return new MatchStyle(halo, recolour, dimRest, labels, palette, colourOverride);
    }

    public MatchStyle withColour(Colour colour)
    {
        return new MatchStyle(halo, recolour, dimRest, labels, palette, Optional.of(colour));
    }

    /** The colour of the match at an index, counting from 0. */
    public Colour colourOfMatch(int index)
    {
        return colourOverride.orElseGet(() -> palette.get(index % palette.size()));
    }
}
