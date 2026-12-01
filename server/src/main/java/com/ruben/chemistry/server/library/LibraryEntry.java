package com.ruben.chemistry.server.library;

import java.util.List;

/** A molecule of the library, with its SMILES and lower-cased categories. */
public record LibraryEntry(String name, String smiles, List<String> classes)
{
}
