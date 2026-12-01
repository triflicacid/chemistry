package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.quantum.field.MolecularOrbitals;
import com.ruben.chemistry.quantum.field.OrbitalComposition;
import com.ruben.chemistry.quantum.field.PlaneSymmetry;
import com.ruben.chemistry.space.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Molecular orbitals (Hartree-Fock energy levels) of a session, or of some of its molecules each on its own.
 *
 * @param status {@code complete}, {@code unavailable} if there are no orbitals of the kind asked for (e.g. closed-shell
 *     for unpaired electrons), or {@code failed}
 * @param requested the model the client asked for, not always the one used
 * @param fragments the molecules asked for, each as an atom of it, in order; empty for the whole session as one
 * @param model {@code rhf}, {@code uhf}, {@code rohf}, or {@code mixed} if molecules differ; {@code null} if none
 * @param electrons electrons treated explicitly, i.e. excluding any core replaced by a core potential; zero if no orbitals
 * @param channels per molecule asked for, one set of orbitals or one per spin if unrestricted
 * @param totalEnergy in hartree, summed over molecules; {@code null} if no orbitals
 * @param iterations total Fock builds; {@code null} if no orbitals
 * @param elapsedMs milliseconds
 * @param message why there are no orbitals, or {@code null}
 */
public record OrbitalReport(
        String type,
        String sessionId,
        long version,
        String status,
        String requested,
        List<String> fragments,
        String model,
        int electrons,
        List<Channel> channels,
        Double totalEnergy,
        Integer iterations,
        long elapsedMs,
        String message)
{
    /** The type this message is sent as. */
    public static final String TYPE = "orbitals.result";

    /** The model name of a result whose molecules were not all calculated the same way. */
    public static final String MIXED = "mixed";

    /**
     * One set of orbitals.
     *
     * @param fragment an atom of the molecule, or {@code null} for the session as one
     * @param spin {@code restricted}, {@code alpha} or {@code beta}
     * @param homo index of the highest occupied orbital, or {@code null} if none is
     * @param atoms the atoms calculated, in the order of the orbitals' weights
     * @param flatness root-mean-square distance of the atoms from their best-fit plane, in ångström; {@code null} if fewer than three or collinear
     * @param levels lowest energy first
     */
    public record Channel(String fragment, String spin, Integer homo, List<String> atoms, Double flatness, List<Level> levels)
    {
    }

    /**
     * One orbital.
     *
     * @param index counting from the lowest in energy at zero
     * @param energy in hartree
     * @param occupancy electrons held: 0, 1 or 2
     * @param weights per atom in the channel's atom order, the share in its s, then p, then d and higher functions; sums to one
     * @param pi 0 for sigma to 1 for pi: the share in p functions pointing out of the atoms' plane; {@code null} if the atoms are not flat enough
     */
    public record Level(int index, double energy, int occupancy, List<Double> weights, Double pi)
    {
    }

    /**
     * The orbitals of one molecule, or of the whole session.
     *
     * @param fragment an atom of the molecule, or {@code null} for the whole session
     * @param atoms the atom of each site, in site order
     * @param positions of those atoms, in ångström
     */
    public record Piece(String fragment, String model, MolecularOrbitals orbitals, List<String> atoms, List<Vec3> positions)
    {
    }

    /** Builds the levels with no time taken yet: see {@link #elapsed}. */
    public static OrbitalReport of(StudioSession session, StudioSession.Described described, String requested, List<String> fragments, List<Piece> pieces)
    {
        List<Channel> channels = new ArrayList<>();
        int electrons = 0;
        int iterations = 0;
        double energy = 0.0;
        for (Piece piece : pieces)
        {
            energy += piece.orbitals().totalEnergy();
            iterations += piece.orbitals().iterations();
            PlaneSymmetry.Plane plane = PlaneSymmetry.fit(piece.positions());
            Double flatness = plane == null ? null : Math.round(plane.flatness() * 1.0e3) / 1.0e3;
            for (MolecularOrbitals.Channel channel : piece.orbitals().channels())
            {
                List<Level> levels = new ArrayList<>(channel.energies().length);
                for (int index = 0; index < channel.energies().length; index++)
                {
                    Double pi = plane != null && plane.flat() ? Math.round(PlaneSymmetry.piShare(piece.orbitals(), channel, index, plane.normal()) * 1.0e4) / 1.0e4 : null;
                    levels.add(new Level(index, channel.energies()[index], channel.occupancy()[index], weights(piece, channel, index), pi));
                    electrons += channel.occupancy()[index];
                }
                channels.add(new Channel(piece.fragment(), channel.spin(), channel.homo() < 0 ? null : channel.homo(), piece.atoms(), flatness, List.copyOf(levels)));
            }
        }

        long kinds = pieces.stream().map(Piece::model).distinct().count();
        String model = kinds == 1 ? pieces.getFirst().model() : MIXED;
        return new OrbitalReport(TYPE, session.sessionId(), described.version(), "complete", requested, List.copyOf(fragments), model, electrons,
                List.copyOf(channels), energy, iterations, 0, null);
    }

    /** The share of an orbital on each atom by kind of function, rounded to four places. */
    private static List<Double> weights(Piece piece, MolecularOrbitals.Channel channel, int index)
    {
        double[][] shares = OrbitalComposition.gross(piece.orbitals(), channel, index, piece.atoms().size());
        List<Double> flat = new ArrayList<>(shares.length * OrbitalComposition.KINDS);
        for (double[] site : shares)
        {
            for (double kind : site)
            {
                flat.add(Math.round(kind * 1.0e4) / 1.0e4);
            }
        }
        return List.copyOf(flat);
    }

    public OrbitalReport elapsed(long milliseconds)
    {
        return new OrbitalReport(type, sessionId, version, status, requested, fragments, model, electrons, channels, totalEnergy, iterations, milliseconds, message);
    }

    /** A report that there are no orbitals to show. */
    public static OrbitalReport unavailable(StudioSession session, long version, String requested, List<String> fragments, String message)
    {
        return new OrbitalReport(TYPE, session.sessionId(), version, "unavailable", requested, List.copyOf(fragments), null, 0, List.of(), null, null, 0, message);
    }

    /** A report that the orbitals could not be calculated. */
    public static OrbitalReport failed(StudioSession session, long version, String requested, List<String> fragments, long elapsedMs, String message)
    {
        return new OrbitalReport(TYPE, session.sessionId(), version, "failed", requested, List.copyOf(fragments), null, 0, List.of(), null, null, elapsedMs, message);
    }
}
