package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.canonical.CanonicalRanker;
import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.core.Hydrogens;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.core.PiSystem;
import com.ruben.chemistry.formula.FormulaSettings;
import com.ruben.chemistry.formula.FormulaStyle;
import com.ruben.chemistry.formula.MolecularFormula;
import com.ruben.chemistry.render.ElementColours;
import com.ruben.chemistry.server.molecule.Camera;
import com.ruben.chemistry.smiles.SmilesWriter;
import com.ruben.chemistry.space.ElementData;
import com.ruben.chemistry.space.Pose;
import com.ruben.chemistry.space.Vec3;
import com.ruben.chemistry.util.IdentitySet;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Everything a client needs to draw a session, as a {@code session.state} message.
 *
 * @param sequence the sequence number of the message this answers, or {@code null} if none
 * @param sourceMoleculeId the stored molecule the session was opened from
 * @param savedMoleculeId the molecule last saved, or {@code null} if none
 * @param smiles as a chemist would write it, hydrogens counted
 * @param atoms every atom of the working graph, counted hydrogens included
 * @param locked the atoms and bonds that refuse an edit
 * @param transform where the molecule sits in the scene; atom positions are in the molecule's own frame
 * @param camera the client's last reported camera, or {@code null} if never reported
 */
public record StudioState(
        String type,
        Long sequence,
        String sessionId,
        long version,
        String sourceMoleculeId,
        String savedMoleculeId,
        String smiles,
        List<AtomState> atoms,
        List<BondState> bonds,
        List<FragmentState> fragments,
        List<String> locked,
        Pose transform,
        Camera camera,
        boolean canUndo,
        boolean canRedo)
{
    /** The type this message is sent as. */
    public static final String TYPE = "session.state";

    /**
     * One atom of the working graph.
     *
     * @param isotope mass number, or 0 if none of its own
     * @param position in ångström
     * @param colour as {@code #rrggbb}
     * @param radius van der Waals radius, in ångström
     * @param wasImplicit whether it is a hydrogen the source molecule counted rather than wrote
     */
    public record AtomState(
            String id,
            String element,
            int isotope,
            int charge,
            boolean aromatic,
            Vec3 position,
            String colour,
            double radius,
            boolean wasImplicit)
    {
    }

    /**
     * One bond of the working graph.
     *
     * @param aromatic whether the bond lies in an aromatic system
     */
    public record BondState(String id, String first, String second, BondOrder order, boolean aromatic)
    {
    }

    /**
     * One disconnected part of the molecule.
     *
     * @param name what to show it as
     * @param atoms the IDs of its atoms
     * @param smiles as for the whole molecule: hydrogens counted
     * @param canonicalSmiles {@code null} if it could not be written
     */
    public record FragmentState(String key, String name, List<String> atoms, String smiles, String canonicalSmiles, FormulaState formula)
    {
    }

    /**
     * A molecule's formulae, each written in Unicode.
     *
     * @param molecular every atom counted together, e.g. {@code C₂H₆O}
     * @param empirical the simplest whole-number ratio, e.g. {@code CH₂O}
     * @param condensed e.g. {@code CH₃CH₂OH}, or {@code null} if it could not be written
     */
    public record FormulaState(String molecular, String empirical, String condensed)
    {
    }

    /** The full state of a session; {@code sequence} is {@code null} if no message is being answered. */
    public static StudioState of(StudioSession session, Long sequence)
    {
        Molecule molecule = session.molecule();
        Set<Bond> aromatic = aromaticBonds(molecule);

        List<AtomState> atoms = new ArrayList<>();
        for (Atom atom : molecule.atoms())
        {
            String id = session.atomId(atom);
            int number = ElementData.numberOf(atom.element());
            atoms.add(new AtomState(
                    id,
                    atom.element(),
                    atom.isotope().orElse(0),
                    atom.charge(),
                    atom.aromatic(),
                    session.positionOf(id),
                    ElementColours.of(atom.element()).hex(),
                    ElementData.vanDerWaalsRadius(number),
                    session.wasImplicit(id)));
        }

        List<BondState> bonds = new ArrayList<>();
        for (Bond bond : molecule.bonds())
        {
            bonds.add(new BondState(
                    session.bondId(bond),
                    session.atomId(bond.first()),
                    session.atomId(bond.second()),
                    bond.order(),
                    aromatic.contains(bond)));
        }

        List<Molecule> parts = molecule.fragments();
        List<FragmentState> fragments = new ArrayList<>();
        for (int part = 0; part < parts.size(); part++)
        {
            // fragments share atoms with their molecule, so the session already names them
            Molecule counted = Hydrogens.asCounts(parts.get(part));
            fragments.add(new FragmentState(
                    "f" + (part + 1),
                    "Fragment " + (part + 1),
                    parts.get(part).atoms().stream().map(session::atomId).toList(),
                    SmilesWriter.write(counted),
                    canonical(counted),
                    formulae(counted)));
        }

        return new StudioState(
                TYPE,
                sequence,
                session.sessionId(),
                session.version(),
                session.sourceMoleculeId(),
                session.savedMoleculeId(),
                session.smiles(),
                atoms,
                bonds,
                fragments,
                List.copyOf(session.locked()),
                session.pose(),
                session.camera().orElse(null),
                session.canUndo(),
                session.canRedo());
    }

    private static FormulaState formulae(Molecule molecule)
    {
        MolecularFormula molecular = MolecularFormula.of(molecule);
        String condensed;
        try
        {
            condensed = FormulaSettings.condensed().withStyle(FormulaStyle.UNICODE).write(molecule);
        }
        catch (RuntimeException unwritable)
        {
            // an unwritable condensed form must not stop the rest of the state being sent
            condensed = null;
        }
        return new FormulaState(molecular.toUnicode(), molecular.empirical().toUnicode(), condensed);
    }

    /** The canonical SMILES, or {@code null} if the molecule cannot be ranked, so the rest of the state can still be sent. */
    private static String canonical(Molecule molecule)
    {
        try
        {
            return new SmilesWriter(molecule).setRanker(new CanonicalRanker()).write();
        }
        catch (RuntimeException unrankable)
        {
            return null;
        }
    }

    private static Set<Bond> aromaticBonds(Molecule molecule)
    {
        Set<Bond> aromatic = IdentitySet.of();

        for (PiSystem system : molecule.piSystems())
        {
            if (system.isAromatic())
            {
                aromatic.addAll(system.bonds());
            }
        }

        return aromatic;
    }
}
