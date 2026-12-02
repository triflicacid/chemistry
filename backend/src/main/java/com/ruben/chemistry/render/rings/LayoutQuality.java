package com.ruben.chemistry.render.rings;

import com.ruben.chemistry.render.Point;

/** Measures how well a drawing reads: how clear it keeps of itself and whether it hides a bend. */
public final class LayoutQuality
{
    /** The length below which a length counts as nothing. */
    private static final double EPSILON = 1e-9;

    /** An angle between two bonds with a cosine below this is drawn as one straight line. */
    private static final double STRAIGHT_COSINE = -0.94;

    /** An angle between two bonds with a cosine above this is drawn as one bond on top of the other. */
    private static final double SHARP_COSINE = 0.94;

    private LayoutQuality()
    {
    }

    /**
     * Counts the pairs of bonds at an atom that are drawn as one line, whether near straight or lying on each other.
     *
     * @param bonds each bond as the pair of atom indices it joins
     */
    public static int hiddenBends(Point[] points, int[][] bonds)
    {
        boolean[][] joined = joinedPairs(points.length, bonds);
        int hidden = 0;
        for (int centre = 0; centre < points.length; centre++)
        {
            for (int first = 0; first < points.length; first++)
            {
                for (int second = first + 1; second < points.length; second++)
                {
                    if (!joined[centre][first] || !joined[centre][second])
                    {
                        continue;
                    }
                    Point one = points[first].minus(points[centre]);
                    Point other = points[second].minus(points[centre]);
                    double lengths = one.length() * other.length();
                    if (lengths <= EPSILON)
                    {
                        continue;
                    }
                    double cosine = (one.x() * other.x() + one.y() * other.y()) / lengths;
                    if (cosine < STRAIGHT_COSINE || cosine > SHARP_COSINE)
                    {
                        hidden++;
                    }
                }
            }
        }
        return hidden;
    }

    /** The distance between the closest two unbonded atoms, or {@link Double#MAX_VALUE} if there are none. */
    public static double minimumAtomDistance(Point[] points, int[][] bonds)
    {
        boolean[][] joined = joinedPairs(points.length, bonds);
        double closest = Double.MAX_VALUE;
        for (int first = 0; first < points.length; first++)
        {
            for (int second = first + 1; second < points.length; second++)
            {
                if (!joined[first][second])
                {
                    closest = Math.min(closest, points[first].distanceTo(points[second]));
                }
            }
        }
        return closest;
    }

    /** Counts the pairs of bonds that share no atom and cross. */
    public static int crossings(Point[] points, int[][] bonds)
    {
        int crossings = 0;
        for (int first = 0; first < bonds.length; first++)
        {
            for (int second = first + 1; second < bonds.length; second++)
            {
                if (crosses(points, bonds[first], bonds[second]))
                {
                    crossings++;
                }
            }
        }
        return crossings;
    }

    /** Whether two bonds share no atom but cross. */
    public static boolean crosses(Point[] points, int[] first, int[] second)
    {
        if (first[0] == second[0] || first[0] == second[1] || first[1] == second[0] || first[1] == second[1])
        {
            return false;
        }
        return segmentsCross(points[first[0]], points[first[1]], points[second[0]], points[second[1]]);
    }

    /** How far the worst bond is from the length every bond is meant to have. */
    public static double lengthError(Point[] points, int[][] bonds, double length)
    {
        double worst = 0;
        for (int[] bond : bonds)
        {
            worst = Math.max(worst, Math.abs(points[bond[0]].distanceTo(points[bond[1]]) - length));
        }
        return worst;
    }

    /** Whether the segment from {@code a} to {@code b} touches or crosses the one from {@code c} to {@code d}. */
    public static boolean segmentsCross(Point a, Point b, Point c, Point d)
    {
        double first = orientation(a, b, c);
        double second = orientation(a, b, d);
        double third = orientation(c, d, a);
        double fourth = orientation(c, d, b);
        if (((first > EPSILON && second < -EPSILON) || (first < -EPSILON && second > EPSILON))
            && ((third > EPSILON && fourth < -EPSILON) || (third < -EPSILON && fourth > EPSILON)))
        {
            return true;
        }
        return (Math.abs(first) <= EPSILON && withinSpan(a, b, c))
            || (Math.abs(second) <= EPSILON && withinSpan(a, b, d))
            || (Math.abs(third) <= EPSILON && withinSpan(c, d, a))
            || (Math.abs(fourth) <= EPSILON && withinSpan(c, d, b));
    }

    /** Whether a point on a line lies between its two ends. */
    private static boolean withinSpan(Point from, Point to, Point point)
    {
        return point.x() >= Math.min(from.x(), to.x()) - EPSILON
            && point.x() <= Math.max(from.x(), to.x()) + EPSILON
            && point.y() >= Math.min(from.y(), to.y()) - EPSILON
            && point.y() <= Math.max(from.y(), to.y()) + EPSILON;
    }

    /** Positive if {@code c} lies anticlockwise of the line from {@code a} to {@code b}, negative if clockwise, zero if on it. */
    private static double orientation(Point a, Point b, Point c)
    {
        return b.minus(a).cross(c.minus(a));
    }

    /** Which pairs of atoms are joined directly. */
    private static boolean[][] joinedPairs(int count, int[][] bonds)
    {
        boolean[][] joined = new boolean[count][count];
        for (int[] bond : bonds)
        {
            joined[bond[0]][bond[1]] = true;
            joined[bond[1]][bond[0]] = true;
        }
        return joined;
    }
}
