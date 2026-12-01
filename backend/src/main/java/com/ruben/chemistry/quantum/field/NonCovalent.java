package com.ruben.chemistry.quantum.field;

import com.ruben.chemistry.quantum.Units;
import com.ruben.chemistry.quantum.basis.ContractedGaussian;
import com.ruben.chemistry.quantum.linalg.Matrix;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The reduced density gradient and signed density used for non-covalent interaction plots.
 *
 * <p>{@code s = |∇ρ| / (2 (3π²)^(1/3) ρ^(4/3))} is small at bond critical points and where molecules touch; the sign of the Hessian's middle
 * eigenvalue separates attractive contacts (negative, e.g. hydrogen bonds) from repulsive ones (positive, e.g. clashes, ring interiors).
 */
public final class NonCovalent
{
    /** Reduced gradient assigned where there is no density; above any plotted isovalue. */
    public static final float FAR = 100.0f;

    /** Density (electrons per cubic bohr) below which a point is treated as empty space. */
    private static final double EMPTY = 1.0e-10;

    /** Makes the reduced gradient dimensionless: {@code 1 / (2 (3π²)^(1/3))}. */
    private static final double SCALE = 1.0 / (2.0 * Math.cbrt(3.0 * Math.PI * Math.PI));

    private NonCovalent()
    {
    }

    /**
     * Both fields on a grid, each with x fastest, then y, then z.
     *
     * @param reducedGradient reduced density gradient, {@link #FAR} where there is no density
     * @param signedDensity density in electrons per cubic bohr, signed by the Hessian's middle eigenvalue
     */
    public record Fields(float[] reducedGradient, float[] signedDensity)
    {
    }

    /**
     * Evaluates both fields at each grid point.
     *
     * @param grid points in ångström
     * @param check called once per grid slice; may abort by throwing
     */
    public static Fields evaluate(MolecularOrbitals orbitals, FieldGrid grid, Runnable check)
    {
        List<ContractedGaussian> functions = orbitals.basis().functions();
        Matrix density = orbitals.density();
        int n = functions.size();
        double[][] p = new double[n][n];
        for (int row = 0; row < n; row++)
        {
            for (int column = 0; column < n; column++)
            {
                p[row][column] = density.get(row, column);
            }
        }

        float[] gradient = new float[grid.size()];
        float[] signed = new float[grid.size()];
        IntStream.range(0, grid.nz()).parallel().forEach(k ->
        {
            check.run();
            double z = Units.toBohr(grid.origin().z() + k * grid.spacing());
            double[][] chi = new double[ContractedGaussian.DERIVATIVES][n];
            double[][] applied = new double[4][n];
            double[] at = new double[ContractedGaussian.DERIVATIVES];
            for (int j = 0; j < grid.ny(); j++)
            {
                double y = Units.toBohr(grid.origin().y() + j * grid.spacing());
                for (int i = 0; i < grid.nx(); i++)
                {
                    double x = Units.toBohr(grid.origin().x() + i * grid.spacing());
                    for (int mu = 0; mu < n; mu++)
                    {
                        functions.get(mu).derivativesAt(x, y, z, at);
                        for (int d = 0; d < ContractedGaussian.DERIVATIVES; d++)
                        {
                            chi[d][mu] = at[d];
                        }
                    }

                    // density matrix times the values and the three slopes; enough for the density's second derivatives
                    for (int part = 0; part < 4; part++)
                    {
                        for (int mu = 0; mu < n; mu++)
                        {
                            double sum = 0.0;
                            for (int nu = 0; nu < n; nu++)
                            {
                                sum += p[mu][nu] * chi[part][nu];
                            }
                            applied[part][mu] = sum;
                        }
                    }

                    int index = grid.indexOf(i, j, k);
                    double[] result = fieldsAt(chi, applied, n);
                    gradient[index] = (float) result[0];
                    signed[index] = (float) result[1];
                }
            }
        });
        return new Fields(gradient, signed);
    }

    /**
     * The reduced gradient and signed density at a point.
     *
     * @param chi basis function values and derivatives, in the order of {@link ContractedGaussian#derivativesAt}
     * @param applied density matrix times the function values, then times each of the three slopes
     */
    private static double[] fieldsAt(double[][] chi, double[][] applied, int n)
    {
        double rho = 0.0;
        double[] slope = new double[3];
        double[][] hessian = new double[3][3];
        // second derivatives of the basis functions pair with the density matrix applied to the values
        int[][] pairs = {{0, 0, 4}, {1, 1, 5}, {2, 2, 6}, {0, 1, 7}, {0, 2, 8}, {1, 2, 9}};
        for (int mu = 0; mu < n; mu++)
        {
            rho += chi[0][mu] * applied[0][mu];
            for (int a = 0; a < 3; a++)
            {
                slope[a] += 2.0 * chi[1 + a][mu] * applied[0][mu];
            }
            for (int[] pair : pairs)
            {
                int a = pair[0];
                int b = pair[1];
                hessian[a][b] += 2.0 * (chi[1 + a][mu] * applied[1 + b][mu] + applied[0][mu] * chi[pair[2]][mu]);
            }
        }

        if (!(rho > EMPTY))
        {
            return new double[]{FAR, 0.0};
        }

        double length = Math.sqrt(slope[0] * slope[0] + slope[1] * slope[1] + slope[2] * slope[2]);
        double reduced = Math.min(FAR, SCALE * length / Math.pow(rho, 4.0 / 3.0));
        double middle = middleEigenvalue(hessian[0][0], hessian[1][1], hessian[2][2], hessian[0][1], hessian[0][2], hessian[1][2]);
        return new double[]{reduced, rho * Math.signum(middle)};
    }

    /** The middle eigenvalue of the symmetric matrix with the given second and mixed derivatives. */
    static double middleEigenvalue(double xx, double yy, double zz, double xy, double xz, double yz)
    {
        double offDiagonal = xy * xy + xz * xz + yz * yz;
        double mean = (xx + yy + zz) / 3.0;
        if (offDiagonal == 0.0)
        {
            double[] diagonal = {xx, yy, zz};
            Arrays.sort(diagonal);
            return diagonal[1];
        }

        double spread = Math.sqrt(((xx - mean) * (xx - mean) + (yy - mean) * (yy - mean) + (zz - mean) * (zz - mean) + 2.0 * offDiagonal) / 6.0);
        // determinant of (matrix - mean) / spread has eigenvalues 2 cos(angle + 2πk/3)
        double bxx = (xx - mean) / spread;
        double byy = (yy - mean) / spread;
        double bzz = (zz - mean) / spread;
        double bxy = xy / spread;
        double bxz = xz / spread;
        double byz = yz / spread;
        double determinant = bxx * (byy * bzz - byz * byz) - bxy * (bxy * bzz - byz * bxz) + bxz * (bxy * byz - byy * bxz);
        double angle = Math.acos(Math.clamp(determinant / 2.0, -1.0, 1.0)) / 3.0;
        double largest = mean + spread * 2.0 * Math.cos(angle);
        double smallest = mean + spread * 2.0 * Math.cos(angle + 2.0 * Math.PI / 3.0);
        // eigenvalues sum to the trace, so the middle one is the remainder
        return 3.0 * mean - largest - smallest;
    }
}
