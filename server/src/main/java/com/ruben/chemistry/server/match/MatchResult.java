package com.ruben.chemistry.server.match;

import com.ruben.chemistry.query.Match;

import java.util.List;

/**
 * The matches of a SMARTS pattern in a molecule.
 *
 * @param total how many matches the pattern has
 * @param shown the first matches, up to the maximum to show
 */
public record MatchResult(MatchOptionsMapper.Matching matching, int total, List<Match> shown)
{
}
