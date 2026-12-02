package com.ruben.chemistry.render;

import java.util.ArrayList;
import java.util.List;

/** Shares the directions leaving an atom out between its neighbours. */
public final class AngleFan
{
    /** A whole turn, in radians. */
    public static final double TURN = Math.PI * 2;

    /** Spacing difference below which the earlier gap wins. */
    private static final double TIE = 1e-9;

    private AngleFan()
    {
    }

    /** Spreads directions evenly over the whole circle, starting at {@code start} radians. */
    static double[] evenlyAround(double start, int slots)
    {
        double[] directions = new double[slots];
        for (int slot = 0; slot < slots; slot++)
        {
            directions[slot] = start + slot * TURN / slots;
        }
        return directions;
    }

    /**
     * Fills the gaps between fixed directions, splitting the roomiest gap each time.
     *
     * @param fixed directions in radians, which must not be empty
     * @return the new directions, roomiest first
     */
    public static List<Double> fillGaps(List<Double> fixed, int count)
    {
        if (fixed.isEmpty())
        {
            throw new IllegalArgumentException("Gaps can only be filled between directions that are already fixed");
        }
        if (count <= 0)
        {
            return List.of();
        }

        double[] edges = fixed.stream().mapToDouble(AngleFan::normalise).sorted().toArray();
        int gaps = edges.length;
        double[] span = new double[gaps];
        for (int gap = 0; gap < gaps; gap++)
        {
            // the last gap wraps round to the first edge
            double end = gap + 1 < gaps ? edges[gap + 1] : edges[0] + TURN;
            span[gap] = end - edges[gap];
        }

        // earliest directions returned get the most space
        int[] taken = new int[gaps];
        int[] chosenGap = new int[count];
        for (int slot = 0; slot < count; slot++)
        {
            int roomiest = 0;
            for (int gap = 1; gap < gaps; gap++)
            {
                if (spacingAfter(span, taken, gap) > spacingAfter(span, taken, roomiest) + TIE)
                {
                    roomiest = gap;
                }
            }
            taken[roomiest]++;
            chosenGap[slot] = roomiest;
        }

        int[] used = new int[gaps];
        List<Double> directions = new ArrayList<>(count);
        for (int slot = 0; slot < count; slot++)
        {
            int gap = chosenGap[slot];
            used[gap]++;
            directions.add(edges[gap] + span[gap] * used[gap] / (taken[gap] + 1.0));
        }
        return directions;
    }

    /** The spacing within a gap if it were given one more direction. */
    private static double spacingAfter(double[] span, int[] taken, int gap)
    {
        return span[gap] / (taken[gap] + 2);
    }

    /** Wraps an angle in radians into [0, 2π). */
    public static double normalise(double angle)
    {
        double normalised = angle % TURN;
        return normalised < 0 ? normalised + TURN : normalised;
    }

    /** Reflects an angle across an axis direction, both in radians. */
    static double mirror(double angle, double axis)
    {
        return 2 * axis - angle;
    }
}
