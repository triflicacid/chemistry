package com.ruben.chemistry.space;

/**
 * A point or direction in three dimensions.
 */
public record Vec3(double x, double y, double z)
{
    /** The origin. */
    public static final Vec3 ZERO = new Vec3(0, 0, 0);

    public Vec3 plus(Vec3 other)
    {
        return new Vec3(x + other.x, y + other.y, z + other.z);
    }

    public Vec3 minus(Vec3 other)
    {
        return new Vec3(x - other.x, y - other.y, z - other.z);
    }

    public Vec3 times(double factor)
    {
        return new Vec3(x * factor, y * factor, z * factor);
    }

    public double dot(Vec3 other)
    {
        return x * other.x + y * other.y + z * other.z;
    }

    public Vec3 cross(Vec3 other)
    {
        return new Vec3(y * other.z - z * other.y, z * other.x - x * other.z, x * other.y - y * other.x);
    }

    public double length()
    {
        return Math.sqrt(dot(this));
    }

    public double distanceTo(Vec3 other)
    {
        return minus(other).length();
    }

    /** Returns this scaled to length one, or the zero vector if it has no length. */
    public Vec3 normalised()
    {
        double length = length();
        return length == 0 ? ZERO : times(1 / length);
    }

    /**
     * Returns the angle at the second point, in degrees.
     *
     * @param second the point the angle is at
     */
    public static double angle(Vec3 first, Vec3 second, Vec3 third)
    {
        Vec3 a = first.minus(second).normalised();
        Vec3 b = third.minus(second).normalised();
        return Math.toDegrees(Math.acos(Math.clamp(a.dot(b), -1, 1)));
    }

    /**
     * Returns the dihedral angle about the second-third axis, in degrees from -180 to 180.
     *
     * @return zero when {@code first} and {@code fourth} are on the same side (cis)
     */
    public static double torsion(Vec3 first, Vec3 second, Vec3 third, Vec3 fourth)
    {
        Vec3 before = second.minus(first);
        Vec3 axis = third.minus(second);
        Vec3 after = fourth.minus(third);
        Vec3 normalBefore = before.cross(axis);
        Vec3 normalAfter = axis.cross(after);
        double y = axis.length() * before.dot(normalAfter);
        double x = normalBefore.dot(normalAfter);
        return Math.toDegrees(Math.atan2(y, x));
    }

    /**
     * Returns the triple product of the three unit directions from the centre, which signs the handedness.
     *
     * @return zero when flat, about 0.77 in magnitude for the three ligands of an ideal tetrahedron
     */
    public static double handedness(Vec3 centre, Vec3 first, Vec3 second, Vec3 third)
    {
        Vec3 a = first.minus(centre).normalised();
        Vec3 b = second.minus(centre).normalised();
        Vec3 c = third.minus(centre).normalised();
        return a.dot(b.cross(c));
    }
}
