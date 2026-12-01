package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.space.Vec3;

import java.util.List;

/**
 * The electrostatic potential on a flat grid across the molecule, as shown by a slice plane.
 *
 * @param status {@code complete} or {@code failed}
 * @param fragment an atom of the molecule, or {@code null} for the whole session
 * @param axis the axis the plane is perpendicular to: {@code x}, {@code y} or {@code z}
 * @param position 0 to 1 along the molecule's box in that axis
 * @param corners in the session's frame, in ångström, or {@code null} if there is no field: low-low, high-low, high-high, low-high
 *     of the plane's two axes, which are the other two in cyclic order (x then y, y then z, z then x)
 * @param width points along the first plane axis; zero if there is no field
 * @param height points along the second
 * @param potential hartree per elementary charge as little-endian float32 in base64, first plane axis fastest; {@code null} if there is no field
 * @param min {@code null} if there is no field
 * @param max {@code null} if there is no field
 * @param elapsedMs milliseconds
 * @param message why there is no field, or {@code null}
 */
public record PlaneReport(
        String type,
        String sessionId,
        long version,
        String status,
        String fragment,
        String axis,
        double position,
        List<Vec3> corners,
        int width,
        int height,
        String potential,
        Double min,
        Double max,
        long elapsedMs,
        String message)
{
    /** The type this message is sent as. */
    public static final String TYPE = "plane.result";

    /** Builds the report with no time taken yet: see {@link #elapsed}. */
    public static PlaneReport of(StudioSession session, long version, String fragment, String axis, double position, List<Vec3> corners, int width, int height, float[] potential)
    {
        return new PlaneReport(TYPE, session.sessionId(), version, "complete", fragment, axis, position, List.copyOf(corners), width, height,
                FieldEncoding.encode(potential), FieldEncoding.least(potential), FieldEncoding.greatest(potential), 0, null);
    }

    public PlaneReport elapsed(long milliseconds)
    {
        return new PlaneReport(type, sessionId, version, status, fragment, axis, position, corners, width, height, potential, min, max, milliseconds, message);
    }

    /** A failed report carrying only the reason. */
    public static PlaneReport failed(StudioSession session, long version, String fragment, String axis, double position, long elapsedMs, String message)
    {
        return new PlaneReport(TYPE, session.sessionId(), version, "failed", fragment, axis, position, null, 0, 0, null, null, null, elapsedMs, message);
    }
}
