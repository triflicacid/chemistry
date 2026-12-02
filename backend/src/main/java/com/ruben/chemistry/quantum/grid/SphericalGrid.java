package com.ruben.chemistry.quantum.grid;

/**
 * Unit vectors with weights that sum to {@code 4 pi}.
 *
 * @param x x components
 * @param y y components
 * @param z z components
 */
public record SphericalGrid(double[] x, double[] y, double[] z, double[] weights)
{
    /**
     * A product grid of Gauss-Legendre points in the cosine of the polar angle and equally spaced azimuths.
     *
     * @param polarPoints the polar Gauss-Legendre points, with twice as many azimuths, giving {@code 2 * polarPoints^2} directions
     * @throws IllegalArgumentException if {@code polarPoints} is less than 1
     */
    public static SphericalGrid product(int polarPoints)
    {
        GaussLegendre polar = GaussLegendre.of(polarPoints);
        int azimuths = 2 * polarPoints;
        int count = polarPoints * azimuths;
        double[] x = new double[count];
        double[] y = new double[count];
        double[] z = new double[count];
        double[] weights = new double[count];
        int index = 0;
        for (int i = 0; i < polarPoints; i++)
        {
            double cosine = polar.nodes()[i];
            double sine = Math.sqrt(1.0 - cosine * cosine);
            for (int j = 0; j < azimuths; j++)
            {
                double phi = 2.0 * Math.PI * j / azimuths;
                x[index] = sine * Math.cos(phi);
                y[index] = sine * Math.sin(phi);
                z[index] = cosine;
                weights[index] = polar.weights()[i] * 2.0 * Math.PI / azimuths;
                index++;
            }
        }
        return new SphericalGrid(x, y, z, weights);
    }

    public int size()
    {
        return weights.length;
    }
}
