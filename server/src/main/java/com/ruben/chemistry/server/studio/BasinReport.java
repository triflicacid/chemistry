package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.quantum.field.ElfBasins;
import com.ruben.chemistry.quantum.field.FieldGrid;
import com.ruben.chemistry.space.Vec3;

import java.util.List;

/**
 * The electron localisation function and its basins (lone pairs and bonds) on a grid.
 *
 * @param status {@code complete} or {@code failed}
 * @param fragment an atom of the molecule, or {@code null} for the whole session
 * @param grid in ångström, or {@code null} if there is no field
 * @param values ELF in [0, 1] as base64 little-endian float32, x fastest then y then z; {@code null} if there is no field
 * @param labels basin id per point, 0 for none, same encoding; {@code null} if there is no field
 * @param basins most localised first
 * @param elapsedMs milliseconds
 * @param message why there is no field, or {@code null}
 */
public record BasinReport(
        String type,
        String sessionId,
        long version,
        String status,
        String fragment,
        FieldGrid grid,
        String values,
        String labels,
        List<Basin> basins,
        long elapsedMs,
        String message)
{
    /** The type this message is sent as. */
    public static final String TYPE = "basins.result";

    /**
     * One ELF basin.
     *
     * @param id its number in {@code labels}
     * @param attractor in ångström
     * @param elf the value at the attractor
     * @param population electrons held
     * @param kind {@code lone pair}, {@code bond}, {@code multicentre bond} or {@code unattached}
     */
    public record Basin(int id, Vec3 attractor, double elf, double population, String kind, List<String> atoms)
    {
    }

    /** A complete report with zero elapsed time; {@code atoms} maps partition atom indices to identifiers. */
    public static BasinReport of(StudioSession session, long version, String fragment, FieldGrid grid, float[] elf, ElfBasins.Partition partition, List<String> atoms)
    {
        List<Basin> basins = partition.basins().stream()
                .map(basin -> new Basin(basin.id(), basin.attractor(), basin.elf(), basin.population(), basin.kind(), basin.atoms().stream().map(atoms::get).toList()))
                .toList();
        return new BasinReport(TYPE, session.sessionId(), version, "complete", fragment, grid, FieldEncoding.encode(elf), FieldEncoding.encode(partition.labels()), basins, 0, null);
    }

    /** This report with the given elapsed time. */
    public BasinReport elapsed(long milliseconds)
    {
        return new BasinReport(type, sessionId, version, status, fragment, grid, values, labels, basins, milliseconds, message);
    }

    /** A failed report carrying only the reason. */
    public static BasinReport failed(StudioSession session, long version, String fragment, long elapsedMs, String message)
    {
        return new BasinReport(TYPE, session.sessionId(), version, "failed", fragment, null, null, null, List.of(), elapsedMs, message);
    }
}
