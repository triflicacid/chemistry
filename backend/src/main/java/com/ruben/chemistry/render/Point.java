package com.ruben.chemistry.render;

/**
 * A point in depiction space, measured in bond lengths.
 * <p>
 * Axes are mathematical: {@code y} increases upwards and angles run anticlockwise from the positive {@code x} axis.
 */
public record Point(double x, double y)
{
    /** The point at zero. */
    public static final Point ORIGIN = new Point(0, 0);

    /** The point {@code length} from the origin in the direction of {@code angle} radians. */
    public static Point polar(double angle, double length)
    {
        return new Point(Math.cos(angle) * length, Math.sin(angle) * length);
    }

    public Point plus(Point other)
    {
        return new Point(x + other.x, y + other.y);
    }

    /** The vector from {@code other} to this point. */
    public Point minus(Point other)
    {
        return new Point(x - other.x, y - other.y);
    }

    public Point translate(double dx, double dy)
    {
        return new Point(x + dx, y + dy);
    }

    /** This point scaled about the origin. */
    public Point scale(double factor)
    {
        return new Point(x * factor, y * factor);
    }

    /** The {@code z} component of the cross product, positive where {@code other} lies anticlockwise of this vector. */
    public double cross(Point other)
    {
        return x * other.y - y * other.x;
    }

    public double length()
    {
        return Math.hypot(x, y);
    }

    public double distanceTo(Point other)
    {
        return Math.hypot(x - other.x, y - other.y);
    }

    /** This point's direction from the origin in radians. */
    public double angle()
    {
        return Math.atan2(y, x);
    }
}
