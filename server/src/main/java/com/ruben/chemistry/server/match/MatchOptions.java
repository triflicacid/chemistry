package com.ruben.chemistry.server.match;

import com.ruben.chemistry.server.options.OptionSchema;

/**
 * Client options for showing matches; a {@code null} component means "use the default".
 *
 * @param view {@code each} or {@code merged}
 * @param dim fade of everything outside a match, from 0 to 1
 * @param matchColour a hex colour, or blank for a colour per match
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
    public static MatchOptions defaults()
    {
        return new MatchOptions(null, null, null, null, null, null, null);
    }
}
