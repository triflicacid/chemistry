package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.quantum.field.FieldGrid;

/**
 * One scalar field on a grid.
 *
 * @param field one of {@link WavefunctionScheduler#SCALAR_FIELDS}
 * @param status {@code complete} or {@code failed}
 * @param fragment an atom of the molecule, or {@code null} for the whole session
 * @param grid in ångström, or {@code null} if there is no field
 * @param values in the field's unit as base64 little-endian float32, x fastest then y then z; {@code null} if there is no field
 * @param min {@code null} if there is no field
 * @param max {@code null} if there is no field
 * @param elapsedMs milliseconds
 * @param message why there is no field, or {@code null}
 */
public record ScalarFieldReport(
        String type,
        String field,
        String sessionId,
        long version,
        String status,
        String fragment,
        FieldGrid grid,
        String values,
        Double min,
        Double max,
        long elapsedMs,
        String message)
{
    /** The type this message is sent as. */
    public static final String TYPE = "scalar.result";

    /** A complete report with zero elapsed time. */
    public static ScalarFieldReport of(String field, StudioSession session, long version, String fragment, FieldGrid grid, float[] values)
    {
        return new ScalarFieldReport(TYPE, field, session.sessionId(), version, "complete", fragment, grid, FieldEncoding.encode(values),
                FieldEncoding.least(values), FieldEncoding.greatest(values), 0, null);
    }

    /** This report with the given elapsed time. */
    public ScalarFieldReport elapsed(long milliseconds)
    {
        return new ScalarFieldReport(type, field, sessionId, version, status, fragment, grid, values, min, max, milliseconds, message);
    }

    /** A failed report carrying only the reason. */
    public static ScalarFieldReport failed(String field, StudioSession session, long version, String fragment, long elapsedMs, String message)
    {
        return new ScalarFieldReport(TYPE, field, session.sessionId(), version, "failed", fragment, null, null, null, null, elapsedMs, message);
    }
}
