package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.quantum.field.MolecularOrbitals;

import java.util.ArrayList;
import java.util.List;

/**
 * How the orbitals of a whole session are made of the orbitals of its molecules each on its own.
 *
 * @param status {@code complete}, {@code unavailable} if there is no diagram to draw (e.g. one molecule), or {@code failed}
 * @param requested the model the client asked for
 * @param model the kind of calculation made, {@code mixed} if they differ; {@code null} if none was
 * @param parts everything together first, then each molecule in the order of its first atom
 * @param links which whole orbital is made of which molecule orbital
 * @param elapsedMs milliseconds
 * @param message why there is no diagram, or {@code null}
 */
public record InteractionReport(
        String type,
        String sessionId,
        long version,
        String status,
        String requested,
        String model,
        List<Part> parts,
        List<Link> links,
        long elapsedMs,
        String message)
{
    /** The type this message is sent as. */
    public static final String TYPE = "interaction.result";

    /** The least orbital share a link is made for; below it the line is too faint to see. */
    public static final double LEAST_WEIGHT = 0.05;

    /**
     * One calculation's orbitals.
     *
     * @param fragment an atom of the molecule, or {@code null} for everything together
     * @param channels one set of orbitals, or one per spin
     */
    public record Part(String fragment, List<Channel> channels)
    {
    }

    /**
     * One set of orbitals.
     *
     * @param spin {@code restricted}, {@code alpha} or {@code beta}
     * @param homo index of the highest occupied orbital, or {@code null} if none is
     * @param levels lowest energy first
     */
    public record Channel(String spin, Integer homo, List<Level> levels)
    {
    }

    /**
     * One orbital.
     *
     * @param index counting from the lowest in energy at zero
     * @param energy in hartree
     * @param occupancy electrons held: 0, 1 or 2
     */
    public record Level(int index, double energy, int occupancy)
    {
    }

    /**
     * An orbital of the whole that is partly an orbital of a molecule.
     *
     * @param whole orbital index in the whole
     * @param fragment an atom of the molecule
     * @param orbital orbital index in the molecule's set
     * @param weight 0 to 1: the square of the overlap
     */
    public record Link(String spin, int whole, String fragment, int orbital, double weight)
    {
    }

    /** Builds the diagram with no time taken yet: see {@link #elapsed}. */
    public static InteractionReport of(StudioSession session, StudioSession.Described described, String requested, MolecularOrbitals whole, String wholeModel,
            List<MolecularOrbitals> molecules, List<String> moleculeModels, List<String> fragments, List<Link> links)
    {
        List<Part> parts = new ArrayList<>();
        parts.add(part(null, whole));
        for (int m = 0; m < molecules.size(); m++)
        {
            parts.add(part(fragments.get(m), molecules.get(m)));
        }

        List<String> models = new ArrayList<>(moleculeModels);
        models.add(wholeModel);
        String model = models.stream().distinct().count() == 1 ? wholeModel : OrbitalReport.MIXED;
        return new InteractionReport(TYPE, session.sessionId(), described.version(), "complete", requested, model, List.copyOf(parts), List.copyOf(links), 0, null);
    }

    public InteractionReport elapsed(long milliseconds)
    {
        return new InteractionReport(type, sessionId, version, status, requested, model, parts, links, milliseconds, message);
    }

    /** A report that there is no diagram. */
    public static InteractionReport unavailable(StudioSession session, long version, String requested, String message)
    {
        return new InteractionReport(TYPE, session.sessionId(), version, "unavailable", requested, null, List.of(), List.of(), 0, message);
    }

    /** A report that the diagram could not be made. */
    public static InteractionReport failed(StudioSession session, long version, String requested, long elapsedMs, String message)
    {
        return new InteractionReport(TYPE, session.sessionId(), version, "failed", requested, null, List.of(), List.of(), elapsedMs, message);
    }

    private static Part part(String fragment, MolecularOrbitals orbitals)
    {
        List<Channel> channels = new ArrayList<>();
        for (MolecularOrbitals.Channel channel : orbitals.channels())
        {
            List<Level> levels = new ArrayList<>();
            for (int index = 0; index < channel.energies().length; index++)
            {
                levels.add(new Level(index, channel.energies()[index], channel.occupancy()[index]));
            }
            channels.add(new Channel(channel.spin(), channel.homo() < 0 ? null : channel.homo(), List.copyOf(levels)));
        }
        return new Part(fragment, List.copyOf(channels));
    }
}
