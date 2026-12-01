package com.ruben.chemistry.server.library;

import java.io.UncheckedIOException;
import java.util.List;

/** The library of molecules, searchable by name and by category. */
public final class MoleculeLibrary extends Library<LibraryEntry>
{
    private static final char SEPARATOR = ',';
    private static final int COLUMNS = 3;

    private MoleculeLibrary(List<LibraryEntry> entries)
    {
        super(entries, LibraryEntry::name, LibraryEntry::classes);
    }

    /**
     * Loads a {@code name,smiles,classes} CSV file from the classpath.
     *
     * @throws IllegalStateException if the resource is missing
     * @throws UncheckedIOException if it cannot be read
     * @throws IllegalArgumentException if it is malformed
     */
    public static MoleculeLibrary load(String resource)
    {
        return new MoleculeLibrary(LibraryTable.load(resource, SEPARATOR, COLUMNS, MoleculeLibrary::entry));
    }

    /**
     * Parses the text of a {@code name,smiles,classes} CSV file.
     *
     * @throws IllegalArgumentException if it is malformed
     */
    public static MoleculeLibrary parse(String text)
    {
        return new MoleculeLibrary(LibraryTable.parse(text, SEPARATOR, COLUMNS, MoleculeLibrary::entry));
    }

    /** @throws IllegalArgumentException if the name or the SMILES is missing */
    private static LibraryEntry entry(String[] columns)
    {
        if (columns[0].isEmpty() || columns[1].isEmpty())
        {
            throw new IllegalArgumentException("not name,smiles");
        }
        return new LibraryEntry(columns[0], columns[1], LibraryTable.tags(columns[2]));
    }
}
