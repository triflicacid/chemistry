package com.ruben.chemistry.server.match;

import com.ruben.chemistry.query.Match;

import java.util.List;

/**
 * The matches of a SMARTS pattern in a molecule.
 *
 * @param total how many matches the pattern has, of which {@code shown} are kept
 */
public record MatchResult(MatchOptionsMapper.Matching matching, int total, List<Match> shown)
{
}
