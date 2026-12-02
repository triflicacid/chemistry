package com.ruben.chemistry.validate;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.notation.Notation;
import com.ruben.chemistry.validate.checks.AromaticAtomNotInRingCheck;
import com.ruben.chemistry.validate.checks.AromaticBondNotInRingCheck;
import com.ruben.chemistry.validate.checks.BracketCheck;
import com.ruben.chemistry.validate.checks.ChargeAndIsotopeChecks;
import com.ruben.chemistry.validate.checks.ChargeBeyondElectronCountCheck;
import com.ruben.chemistry.validate.checks.EmptyStructureCheck;
import com.ruben.chemistry.validate.checks.ImplausibleChargeCheck;
import com.ruben.chemistry.validate.checks.IsotopeBelowAtomicNumberCheck;
import com.ruben.chemistry.validate.checks.MixedNotationCheck;
import com.ruben.chemistry.validate.checks.OddElectronCountCheck;
import com.ruben.chemistry.validate.checks.RingGeometryChecks;
import com.ruben.chemistry.validate.checks.StereochemistryChecks;
import com.ruben.chemistry.validate.checks.StructureChecks;
import com.ruben.chemistry.validate.checks.SystemAromaticityCheck;
import com.ruben.chemistry.validate.checks.ValenceCheck;
import com.ruben.chemistry.validate.checks.WildcardCheck;
import com.ruben.chemistry.validate.checks.WrittenBondChecks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Checks a molecule that was built permissively. */
public final class MoleculeValidator
{
    /** Every check there is, in the order their findings are reported for one position. */
    private static final List<Check> CHECKS = List.of(
        new EmptyStructureCheck(),
        new StructureChecks(),
        new WildcardCheck(),
        new IsotopeBelowAtomicNumberCheck(),
        new ChargeAndIsotopeChecks(),
        new ValenceCheck(),
        new ChargeBeyondElectronCountCheck(),
        new ImplausibleChargeCheck(),
        new OddElectronCountCheck(),
        new AromaticBondNotInRingCheck(),
        new AromaticAtomNotInRingCheck(),
        new SystemAromaticityCheck(),
        new RingGeometryChecks(),
        new StereochemistryChecks(),
        new MixedNotationCheck(),
        new BracketCheck(),
        new WrittenBondChecks());

    private final ValidationOptions options;

    /** Creates a validator reporting the rules that are on by default. */
    public MoleculeValidator()
    {
        this(ValidationOptions.defaults());
    }

    public MoleculeValidator(ValidationOptions options)
    {
        this.options = options;
    }

    /**
     * Checks a molecule against every reported rule, leaving out the rules that need how it was written.
     *
     * @return what was found, worst first, unmodifiable
     */
    public List<Finding> validate(Molecule molecule)
    {
        return validate(molecule, null);
    }

    /** Checks a molecule against every reported rule, including those that need how it was written. */
    public List<Finding> validate(Molecule molecule, Notation written)
    {
        List<Finding> findings = new ArrayList<>();
        for (Check check : CHECKS)
        {
            if (options.reportsAnyOf(check.rules()))
            {
                Consumer<Finding> collect = finding -> collect(finding, findings);
                // a check is never handed a notation that is not there
                if (written == null)
                {
                    check.check(molecule, collect);
                }
                else
                {
                    check.check(molecule, written, collect);
                }
            }
        }
        findings.sort(orderWithin(molecule));
        return List.copyOf(findings);
    }

    /** Whether any finding is an {@link Severity#ERROR}. */
    public boolean hasErrors(Molecule molecule)
    {
        return validate(molecule).stream().anyMatch(finding -> finding.severity() == Severity.ERROR);
    }

    private void collect(Finding finding, List<Finding> findings)
    {
        if (options.reports(finding.rule()))
        {
            findings.add(finding);
        }
    }

    /** Orders findings by severity, then by the first atom each is about, then by rule. */
    private static Comparator<Finding> orderWithin(Molecule molecule)
    {
        Map<Atom, Integer> positionOf = new IdentityHashMap<>();
        List<Atom> atoms = molecule.atoms();
        for (int position = 0; position < atoms.size(); position++)
        {
            positionOf.put(atoms.get(position), position);
        }
        return Comparator.comparing(Finding::severity)
            .thenComparingInt(finding -> firstPosition(finding, positionOf))
            .thenComparing(Finding::rule);
    }

    /** The position of the first atom the finding is about, or -1. */
    private static int firstPosition(Finding finding, Map<Atom, Integer> positionOf)
    {
        return finding.atoms().stream()
            .mapToInt(atom -> positionOf.getOrDefault(atom, -1))
            .min()
            .orElse(-1);
    }
}
