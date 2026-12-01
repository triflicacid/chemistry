package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.space.Diagnostics;
import com.ruben.chemistry.space.Embedder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How strained a session's geometry is.
 * <p>
 * A bond, angle or contact beyond its tolerance adds severity² − 1, shared equally among its atoms; the strain is the
 * square root of the total, in tolerances. Torsions are left out because an embedded shape is not relaxed into the
 * staggered ideal, so they would show every fresh molecule as strained.
 *
 * @param strain total strain in tolerances, or {@code null} if failed
 * @param findings worst terms beyond their tolerance, worst first
 * @param clashes atom pairs closer than their contact distance, worst first
 * @param atomStrain each atom's share (square root of its terms' sum), in atom order, for atoms at or above {@link #MIN_ATOM_STRAIN}
 * @param message why it failed, or {@code null}
 */
public record GeometryReport(
        String type,
        String sessionId,
        long version,
        String status,
        Double strain,
        List<Finding> findings,
        List<ClashState> clashes,
        List<AtomStrain> atomStrain,
        String message)
{
    public static final String TYPE = "geometry.result";

    public static final int MAX_FINDINGS = 100;

    public static final int MAX_CLASHES = 100;

    /** The least share of the strain an atom needs to be listed. */
    public static final double MIN_ATOM_STRAIN = 0.05;

    /**
     * @param kind {@code bond}, {@code angle} or {@code clash}
     * @param actual ångström for a bond or clash, degrees for an angle
     * @param ideal in the same unit as {@code actual}
     * @param severity tolerances it strays by
     */
    public record Finding(String kind, List<String> atoms, double actual, double ideal, double severity)
    {
    }

    /**
     * @param distance in ångström
     * @param contact the least distance they should be apart, in ångström
     */
    public record ClashState(String first, String second, double distance, double contact)
    {
    }

    public record AtomStrain(String id, double strain)
    {
    }

    public static GeometryReport of(StudioSession session, StudioSession.Snapshot snapshot)
    {
        Molecule molecule = session.molecule();
        Diagnostics diagnostics = Diagnostics.of(molecule, Embedder.placed(molecule, snapshot.positions(), 0), 0);

        // atom lists have no counted hydrogens, so node i is atom i
        List<String> ids = molecule.atoms().stream().map(session::atomId).toList();

        List<Finding> findings = new ArrayList<>();
        for (Diagnostics.Length length : diagnostics.lengths())
        {
            if (length.deviation() > Diagnostics.LENGTH_TOLERANCE)
            {
                findings.add(new Finding("bond", List.of(ids.get(length.first()), ids.get(length.second())),
                        length.actual(), length.ideal(), length.deviation() / Diagnostics.LENGTH_TOLERANCE));
            }
        }
        for (Diagnostics.Angle angle : diagnostics.angles())
        {
            if (angle.deviation() > Diagnostics.ANGLE_TOLERANCE)
            {
                findings.add(new Finding("angle", List.of(ids.get(angle.first()), ids.get(angle.middle()), ids.get(angle.second())),
                        angle.actual(), angle.ideal(), angle.deviation() / Diagnostics.ANGLE_TOLERANCE));
            }
        }
        List<Diagnostics.Clash> clashing = diagnostics.clashes().stream()
                .filter(clash -> clash.overlap() > Diagnostics.CLASH_TOLERANCE)
                .sorted(Comparator.comparingDouble(Diagnostics.Clash::overlap).reversed())
                .toList();
        for (Diagnostics.Clash clash : clashing)
        {
            findings.add(new Finding("clash", List.of(ids.get(clash.first()), ids.get(clash.second())),
                    clash.distance(), clash.contact(), clash.overlap() / Diagnostics.CLASH_TOLERANCE));
        }
        findings.sort(Comparator.comparingDouble(Finding::severity).reversed());

        // excess is severity² − 1, shared among the term's atoms
        double total = 0;
        Map<String, Double> shared = new LinkedHashMap<>();
        for (Finding finding : findings)
        {
            double excess = finding.severity() * finding.severity() - 1;
            total += excess;
            for (String atom : finding.atoms())
            {
                shared.merge(atom, excess / finding.atoms().size(), Double::sum);
            }
        }

        List<ClashState> clashes = clashing.stream()
                .limit(MAX_CLASHES)
                .map(clash -> new ClashState(ids.get(clash.first()), ids.get(clash.second()), clash.distance(), clash.contact()))
                .toList();

        List<AtomStrain> shares = new ArrayList<>();
        for (String id : ids)
        {
            double share = Math.sqrt(shared.getOrDefault(id, 0.0));
            if (share >= MIN_ATOM_STRAIN)
            {
                shares.add(new AtomStrain(id, share));
            }
        }

        return new GeometryReport(TYPE, session.sessionId(), snapshot.version(), "complete", Math.sqrt(total),
                List.copyOf(findings.subList(0, Math.min(findings.size(), MAX_FINDINGS))), clashes, List.copyOf(shares), null);
    }

    public static GeometryReport failed(StudioSession session, long version, String message)
    {
        return new GeometryReport(TYPE, session.sessionId(), version, "failed", null, List.of(), List.of(), List.of(), message);
    }
}
