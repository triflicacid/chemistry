package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.quantum.field.FieldGrid;

/**
 * Electron density and electrostatic potential on a grid.
 *
 * @param fragment an atom of the molecule, or {@code null} for the whole session
 * @param grid in ångström, in the session's frame, or {@code null} if there is no field
 * @param density electrons/bohr³ as base64 little-endian float32, x fastest then y then z; {@code null} if there is no field
 * @param potential hartree per elementary charge, same encoding; NaN away from the density surface; {@code null} if there is no field
 * @param min {@code null} if there is no field
 * @param max {@code null} if there is no field
 * @param elapsedMs milliseconds
 * @param message why there is no field, or {@code null}
 */
public record EspReport(
        String type,
        String sessionId,
        long version,
        String status,
        String fragment,
        FieldGrid grid,
        String density,
        String potential,
        Double min,
        Double max,
        long elapsedMs,
        String message)
{
    public static final String TYPE = "esp.result";

    /** {@code potential} is NaN where it was not found. */
    public static EspReport of(StudioSession session, long version, String fragment, FieldGrid grid, float[] density, float[] potential)
    {
        return new EspReport(TYPE, session.sessionId(), version, "complete", fragment, grid, FieldEncoding.encode(density), FieldEncoding.encode(potential),
                FieldEncoding.least(density), FieldEncoding.greatest(density), 0, null);
    }

    public EspReport elapsed(long milliseconds)
    {
        return new EspReport(type, sessionId, version, status, fragment, grid, density, potential, min, max, milliseconds, message);
    }

    public static EspReport failed(StudioSession session, long version, String fragment, long elapsedMs, String message)
    {
        return new EspReport(TYPE, session.sessionId(), version, "failed", fragment, null, null, null, null, null, elapsedMs, message);
    }
}
