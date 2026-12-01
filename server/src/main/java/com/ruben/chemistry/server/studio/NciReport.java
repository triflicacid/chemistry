package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.quantum.field.FieldGrid;
import com.ruben.chemistry.quantum.field.NonCovalent;

/**
 * Reduced density gradient and signed density for a non-covalent interaction plot, on one grid.
 *
 * @param fragment {@code null} for the whole session
 * @param grid in ångström, or {@code null} if there is no field
 * @param gradient dimensionless, base64 little-endian float32, x fastest then y then z; {@code null} if there is no field
 * @param signed density in e/bohr³, signed by the middle Hessian eigenvalue, same encoding; {@code null} if there is no field
 * @param elapsedMs milliseconds
 */
public record NciReport(
        String type,
        String sessionId,
        long version,
        String status,
        String fragment,
        FieldGrid grid,
        String gradient,
        String signed,
        long elapsedMs,
        String message)
{
    /** The type this message is sent as. */
    public static final String TYPE = "nci.result";

    /** A complete report with no time taken yet. */
    public static NciReport of(StudioSession session, long version, String fragment, FieldGrid grid, NonCovalent.Fields fields)
    {
        return new NciReport(TYPE, session.sessionId(), version, "complete", fragment, grid, FieldEncoding.encode(fields.reducedGradient()),
                FieldEncoding.encode(fields.signedDensity()), 0, null);
    }

    public NciReport elapsed(long milliseconds)
    {
        return new NciReport(type, sessionId, version, status, fragment, grid, gradient, signed, milliseconds, message);
    }

    /** A failed report. */
    public static NciReport failed(StudioSession session, long version, String fragment, long elapsedMs, String message)
    {
        return new NciReport(TYPE, session.sessionId(), version, "failed", fragment, null, null, null, elapsedMs, message);
    }
}
