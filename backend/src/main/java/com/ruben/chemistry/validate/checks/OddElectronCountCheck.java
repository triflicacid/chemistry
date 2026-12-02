package com.ruben.chemistry.validate.checks;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Elements;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.smiles.SmilesWriter;
import com.ruben.chemistry.validate.Check;
import com.ruben.chemistry.validate.Finding;
import com.ruben.chemistry.validate.Rule;

import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Reports {@link Rule#ELECTRONS_ODD}: a species whose electrons do not pair up, such as a radical or d-block ion.
 * The count is a parity, so it cannot say which atom carries the unpaired electron nor see an even number of them.
 */
public final class OddElectronCountCheck implements Check
{
    @Override
    public Set<Rule> rules()
    {
        return Set.of(Rule.ELECTRONS_ODD);
    }

    @Override
    public void check(Molecule molecule, Consumer<Finding> findings)
    {
        for (Molecule fragment : molecule.fragments())
        {
            OptionalInt electrons = electronsOf(fragment);
            if (electrons.isPresent() && electrons.getAsInt() % 2 != 0)
            {
                findings.accept(new Finding(Rule.ELECTRONS_ODD,
                    "'" + SmilesWriter.write(fragment) + "' has " + electrons.getAsInt() + " electrons, an odd number, so one of them is unpaired",
                    fragment.atoms(),
                    fragment.bonds()));
            }
        }
    }

    /** How many electrons the fragment holds, or empty if it holds an atom whose element is not named. */
    private static OptionalInt electronsOf(Molecule fragment)
    {
        int electrons = 0;
        for (Atom atom : fragment.atoms())
        {
            // a wildcard has an unknown element, so the fragment's electrons cannot be counted
            if (!Elements.isSymbol(atom.element()))
            {
                return OptionalInt.empty();
            }
            electrons += Elements.atomicNumberOf(atom.element()) + fragment.totalHydrogenCount(atom) - atom.charge();
        }
        return OptionalInt.of(electrons);
    }
}
