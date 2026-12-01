package com.ruben.chemistry.server.molecule;

import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.notation.Notation;
import com.ruben.chemistry.smiles.SmilesWriter;

/**
 * A molecule read from SMILES.
 *
 * @param source atom and bond positions in the SMILES
 */
public record ParsedMolecule(Molecule molecule, Notation source)
{
    /** Wraps a molecule not read from text, using its own SMILES as the source. */
    public static ParsedMolecule written(Molecule molecule)
    {
        SmilesWriter writer = new SmilesWriter(molecule);
        String smiles = writer.write();
        return new ParsedMolecule(molecule, new Notation(smiles, writer.atomSpans(), writer.bondSpans()));
    }
}
