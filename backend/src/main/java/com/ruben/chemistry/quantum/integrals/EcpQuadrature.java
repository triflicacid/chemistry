package com.ruben.chemistry.quantum.integrals;

/**
 * The numerical grid around each core-potential centre.
 *
 * @param radialPoints points along each ray from the centre
 * @param polarPoints Gauss-Legendre points in the polar angle, giving {@code 2 * polarPoints^2} directions
 * @param radialScale distance in bohr where the radial points are densest, as in {@code RadialGrid.mapped}
 */
public record EcpQuadrature(int radialPoints, int polarPoints, double radialScale)
{
    public static EcpQuadrature defaults()
    {
        return new EcpQuadrature(150, 30, 1.0);
    }
}
