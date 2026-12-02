package com.ruben.chemistry.space;

/**
 * Arithmetic on vectors held as arrays of their components.
 */
public final class Vectors
{
    private Vectors()
    {
    }

    /** Returns the dot product of two vectors of the same length. */
    public static double dot(double[] first, double[] second)
    {
        double sum = 0;
        for (int at = 0; at < first.length; at++)
        {
            sum += first[at] * second[at];
        }
        return sum;
    }

    /** Returns the cross product of two three-component vectors, as long as the area they span. */
    public static double[] cross(double[] first, double[] second)
    {
        return new double[] {
            first[1] * second[2] - first[2] * second[1],
            first[2] * second[0] - first[0] * second[2],
            first[0] * second[1] - first[1] * second[0]};
    }

    /**
     * Scales a three-component vector to length one.
     *
     * @param vector must not have zero length
     */
    public static double[] normalised(double[] vector)
    {
        double length = Math.sqrt(dot(vector, vector));
        return new double[] {vector[0] / length, vector[1] / length, vector[2] / length};
    }

    /**
     * Returns the vector from the second point to the first.
     *
     * @param x the points, as all components of each point in turn
     */
    public static double[] offset(double[] x, int dimensions, int first, int second)
    {
        double[] offset = new double[dimensions];
        for (int axis = 0; axis < dimensions; axis++)
        {
            offset[axis] = x[first * dimensions + axis] - x[second * dimensions + axis];
        }
        return offset;
    }

    /** Returns the largest of the values, ignoring sign. */
    public static double worst(double[] values)
    {
        double worst = 0;
        for (double value : values)
        {
            worst = Math.max(worst, Math.abs(value));
        }
        return worst;
    }
}
