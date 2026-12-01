package com.ruben.chemistry.server.match;

import com.ruben.chemistry.server.options.OptionSchema;

/**
 * Client options for how a SMARTS pattern's matches are shown; a {@code null} component means "use the default".
 * The schema is {@link OptionSchema#optionsMatch()}.
 *
 * @param view {@code each} for a drawing per match, or {@code merged} for one drawing with every match highlighted
 * @param allMatches whether matches covering the same atoms in another order count as matches of their own
 * @param dim how much everything outside a match is faded, from 0 to 1
 * @param matchColour a hex colour to highlight every match in, or blank for a colour each
 */
public record MatchOptions(
        String view,
        Boolean allMatches,
        Integer maxMatches,
        Double dim,
        Boolean labels,
        Boolean recolour,
        String matchColour)
{
    /** Returns options that change nothing. */
    public static MatchOptions defaults()
    {
        return new MatchOptions(null, null, null, null, null, null, null);
    }
}
