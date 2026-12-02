package com.ruben.chemistry.validate.checks;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.core.Valences;
import com.ruben.chemistry.validate.Check;
import com.ruben.chemistry.validate.Finding;
import com.ruben.chemistry.validate.Rule;

import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

/** Reports {@link Rule#NOTATION_UNNECESSARY_BRACKETS}: an atom bracketed where a bare element symbol would do. */
public final class BracketCheck implements Check
{
    @Override
    public Set<Rule> rules()
    {
        return Set.of(Rule.NOTATION_UNNECESSARY_BRACKETS);
    }

    @Override
    public void check(Molecule molecule, Consumer<Finding> findings)
    {
        for (Atom atom : molecule.atoms())
        {
            if (isBracketed(atom) && !needsBrackets(molecule, atom)
                && atom.hydrogenCount().getAsInt() == molecule.hydrogensToFillValence(atom))
            {
                findings.accept(Finding.atAtom(Rule.NOTATION_UNNECESSARY_BRACKETS, atom,
                    "'" + bare(atom) + "' on its own says what the brackets say"));
            }
        }
    }

    private static boolean isBracketed(Atom atom)
    {
        // brackets are the only place a hydrogen count can be written
        return atom.hydrogenCount().isPresent();
    }

    /** Whether anything other than the hydrogen count keeps the bracketed atom in brackets. */
    private static boolean needsBrackets(Molecule molecule, Atom atom)
    {
        return !Valences.areKnownFor(atom.element())
            || atom.isotope().isPresent()
            || atom.charge() != 0
            || atom.atomClass().isPresent()
            || !atom.hydrogenIsotopes().isEmpty()
            || molecule.chiralityOf(atom).isPresent();
    }

    /** The symbol that would write the atom bare, lowercase where it is aromatic. */
    private static String bare(Atom atom)
    {
        return atom.aromatic() ? atom.element().toLowerCase(Locale.ROOT) : atom.element();
    }
}
