package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.quantum.field.FieldGrid;

/**
 * One molecular orbital at every point of a grid.
 *
 * @param type always {@code field.result}
 * @param version the session version the field was calculated from
 * @param status {@code complete} or {@code failed}
 * @param orbital counting from zero at the lowest in energy
 * @param spin {@code restricted}, {@code alpha} or {@code beta}
 * @param fragment an atom of the molecule, or {@code null} for the whole session
 * @param grid in ångström, in the session's frame, or {@code null} if there is no field
 * @param values amplitude as base64 little-endian float32, x fastest then y then z; {@code null} if there is no field
 * @param min least value, or {@code null} if there is no field
 * @param max greatest value, or {@code null} if there is no field
 * @param elapsedMs milliseconds
 * @param message why there is no field, or {@code null}
 */
public record FieldReport(
        String type,
        String sessionId,
        long version,
        String status,
        Integer orbital,
        String spin,
        String fragment,
        FieldGrid grid,
        String values,
        Double min,
        Double max,
        long elapsedMs,
        String message)
{
    /** The type this message is sent as. */
    public static final String TYPE = "field.result";

    /** The kind of field that can be asked for. */
    public static final String ORBITAL = "orbital";

    /** A complete report with zero elapsed time. */
    public static FieldReport of(StudioSession session, long version, int orbital, String spin, String fragment, FieldGrid grid, float[] values)
    {
        return new FieldReport(TYPE, session.sessionId(), version, "complete", orbital, spin, fragment, grid, FieldEncoding.encode(values),
                FieldEncoding.least(values), FieldEncoding.greatest(values), 0, null);
    }

    /** This report with the given elapsed time. */
    public FieldReport elapsed(long milliseconds)
    {
        return new FieldReport(type, sessionId, version, status, orbital, spin, fragment, grid, values, min, max, milliseconds, message);
    }

    /** A failed report carrying only the reason. */
    public static FieldReport failed(StudioSession session, long version, int orbital, String spin, String fragment, long elapsedMs, String message)
    {
        return new FieldReport(TYPE, session.sessionId(), version, "failed", orbital, spin, fragment, null, null, null, null, elapsedMs, message);
    }
}
