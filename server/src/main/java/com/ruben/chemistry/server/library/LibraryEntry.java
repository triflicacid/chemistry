package com.ruben.chemistry.server.library;

import java.util.List;

/** A molecule of the library; categories are lower-cased. */
public record LibraryEntry(String name, String smiles, List<String> classes)
{
}
