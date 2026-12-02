package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.space.Vec3;

import java.util.List;

/**
 * The electrostatic potential on a flat grid across the molecule.
 *
 * @param fragment {@code null} for the whole session
 * @param axis {@code x}, {@code y} or {@code z}, which the plane is perpendicular to
 * @param position 0 to 1 along the molecule's box in that axis
 * @param corners in ångström, low-low, high-low, high-high, low-high of the plane's two axes (the other two in cyclic order); {@code null} if there is no field
 * @param width points along the first plane axis; zero if there is no field
 * @param potential hartree per elementary charge, base64 little-endian float32, first plane axis fastest; {@code null} if there is no field
 * @param min {@code null} if there is no field
 * @param max {@code null} if there is no field
 * @param elapsedMs milliseconds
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

    /** Builds the report with no time taken yet. */
    public static PlaneReport of(StudioSession session, long version, String fragment, String axis, double position, List<Vec3> corners, int width, int height, float[] potential)
    {
        return new PlaneReport(TYPE, session.sessionId(), version, "complete", fragment, axis, position, List.copyOf(corners), width, height,
                FieldEncoding.encode(potential), FieldEncoding.least(potential), FieldEncoding.greatest(potential), 0, null);
    }

    public PlaneReport elapsed(long milliseconds)
    {
        return new PlaneReport(type, sessionId, version, status, fragment, axis, position, corners, width, height, potential, min, max, milliseconds, message);
    }

    /** A failed report. */
    public static PlaneReport failed(StudioSession session, long version, String fragment, String axis, double position, long elapsedMs, String message)
    {
        return new PlaneReport(TYPE, session.sessionId(), version, "failed", fragment, axis, position, null, 0, 0, null, null, null, elapsedMs, message);
    }
}
