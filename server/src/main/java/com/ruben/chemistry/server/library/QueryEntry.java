package com.ruben.chemistry.server.library;

import java.util.List;

/**
 * A SMARTS pattern of the library.
 *
 * @param name the unique name
 * @param classes the lower-cased categories it belongs to
 * @param example a molecule as SMILES that the pattern matches, or blank if none
 */
public record QueryEntry(String name, String smarts, List<String> classes, String description, String example)
{
}
