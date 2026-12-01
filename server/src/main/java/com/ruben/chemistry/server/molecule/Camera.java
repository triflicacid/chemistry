package com.ruben.chemistry.server.molecule;

import com.ruben.chemistry.space.Vec3;

/**
 * A camera in the scene.
 *
 * @param position in angstroms
 * @param target the point it looks at and orbits, in angstroms
 * @param fov vertical field of view, in degrees
 * @param roll turn about the viewing direction from level, in degrees
 */
public record Camera(Vec3 position, Vec3 target, double fov, double roll)
{
    public Camera
    {
        if (position == null || target == null)
        {
            throw new IllegalArgumentException("position and target are required");
        }
        if (!isFinite(position) || !isFinite(target) || !Double.isFinite(roll))
        {
            throw new IllegalArgumentException("The camera must be made of finite numbers");
        }
        if (!(fov > 0 && fov < 180))
        {
            throw new IllegalArgumentException("fov must be between 0 and 180 degrees, but was " + fov);
        }
    }

    private static boolean isFinite(Vec3 point)
    {
        return Double.isFinite(point.x()) && Double.isFinite(point.y()) && Double.isFinite(point.z());
    }
}
