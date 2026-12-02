package com.ruben.chemistry.quantum.grid;

/**
 * Points along a ray from the origin, with weights for integrating {@code f(r) r^2 dr} from 0 to infinity.
 *
 * @param radii positive distances in bohr
 * @param weights already include the factor {@code r^2}
 */
public record RadialGrid(double[] radii, double[] weights)
{
    /**
     * Gauss-Legendre quadrature on {@code x} in [-1, 1], mapped to {@code r = scale (1 + x) / (1 - x)} so points crowd near the origin.
     *
     * @param count at least 1
     * @param scale the distance {@code x = 0} maps to, in bohr, must be positive
     * @throws IllegalArgumentException if {@code count} is less than 1 or {@code scale} is not positive
     */
    public static RadialGrid mapped(int count, double scale)
    {
        if (!(scale > 0.0))
        {
            throw new IllegalArgumentException("scale must be positive, was " + scale);
        }
        GaussLegendre rule = GaussLegendre.of(count);
        double[] radii = new double[count];
        double[] weights = new double[count];
        for (int i = 0; i < count; i++)
        {
            double x = rule.nodes()[i];
            double r = scale * (1.0 + x) / (1.0 - x);
            // dr/dx converts the integral over r into one over x
            double jacobian = 2.0 * scale / ((1.0 - x) * (1.0 - x));
            radii[i] = r;
            weights[i] = rule.weights()[i] * jacobian * r * r;
        }
        return new RadialGrid(radii, weights);
    }

    public int size()
    {
        return radii.length;
    }
}
