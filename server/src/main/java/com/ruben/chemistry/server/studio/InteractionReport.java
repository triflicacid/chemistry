package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.quantum.field.MolecularOrbitals;

import java.util.ArrayList;
import java.util.List;

/**
 * How the orbitals of a whole session are made of those of its molecules.
 *
 * @param status {@code complete}, {@code unavailable} or {@code failed}
 * @param model {@code mixed} if the parts differ; {@code null} if none was made
 * @param parts the whole first, then each molecule in the order of its first atom
 * @param elapsedMs milliseconds
 * @param message {@code null} unless there is no diagram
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

    /** One calculation's orbitals; {@code fragment} is {@code null} for everything together. */
    public record Part(String fragment, List<Channel> channels)
    {
    }

    /**
     * One set of orbitals.
     *
     * @param homo {@code null} if no orbital is occupied
     * @param levels lowest energy first
     */
    public record Channel(String spin, Integer homo, List<Level> levels)
    {
    }

    /** One orbital; {@code energy} is in hartree and {@code occupancy} is 0, 1 or 2. */
    public record Level(int index, double energy, int occupancy)
    {
    }

    /** An orbital of the whole that is partly an orbital of a molecule; {@code weight} is the square of the overlap, 0 to 1. */
    public record Link(String spin, int whole, String fragment, int orbital, double weight)
    {
    }

    /** Builds the diagram with no time taken yet. */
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

    /** A report with no diagram to draw. */
    public static InteractionReport unavailable(StudioSession session, long version, String requested, String message)
    {
        return new InteractionReport(TYPE, session.sessionId(), version, "unavailable", requested, null, List.of(), List.of(), 0, message);
    }

    /** A report that the diagram failed. */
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
