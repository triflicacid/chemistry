package com.ruben.chemistry.server.library;

import java.util.List;

/**
 * A SMARTS pattern of the library.
 *
 * @param classes lower-cased categories
 * @param example a SMILES the pattern matches, or blank if none
 */
public record QueryEntry(String name, String smarts, List<String> classes, String description, String example)
{
}
