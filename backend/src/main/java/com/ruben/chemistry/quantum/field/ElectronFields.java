package com.ruben.chemistry.quantum.field;

import com.ruben.chemistry.quantum.Units;
import com.ruben.chemistry.quantum.basis.ContractedGaussian;
import com.ruben.chemistry.quantum.integrals.ElectrostaticPotential;
import com.ruben.chemistry.quantum.linalg.Matrix;
import com.ruben.chemistry.space.Vec3;

import java.util.List;
import java.util.stream.IntStream;

/**
 * The electron density of a molecule, its spin density and its electrostatic potential, evaluated on a grid.
 */
public final class ElectronFields
{
    private ElectronFields()
    {
    }

    /**
     * The electron density at each grid point, in electrons per cubic bohr (x fastest, then y, then z).
     *
     * @param grid points in ångström
     * @param check called once per grid slice; may abort by throwing
     */
    public static float[] evaluate(MolecularOrbitals orbitals, FieldGrid grid, Runnable check)
    {
        return evaluate(orbitals.basis().functions(), orbitals.density(), grid, check);
    }

    /**
     * The spin density (spin up minus spin down) at each grid point, in electrons per cubic bohr (x fastest, then y, then z).
     *
     * @param grid points in ångström
     * @param check called once per grid slice; may abort by throwing
     */
    public static float[] spin(MolecularOrbitals orbitals, FieldGrid grid, Runnable check)
    {
        return evaluate(orbitals.basis().functions(), orbitals.spinDensity(), grid, check);
    }

    private static float[] evaluate(List<ContractedGaussian> functions, Matrix density, FieldGrid grid, Runnable check)
    {
        int n = functions.size();
        double[][] p = new double[n][n];
        for (int row = 0; row < n; row++)
        {
            for (int column = 0; column < n; column++)
            {
                p[row][column] = density.get(row, column);
            }
        }

        float[] values = new float[grid.size()];
        IntStream.range(0, grid.nz()).parallel().forEach(k ->
        {
            check.run();
            double z = Units.toBohr(grid.origin().z() + k * grid.spacing());
            double[] chi = new double[n];
            for (int j = 0; j < grid.ny(); j++)
            {
                double y = Units.toBohr(grid.origin().y() + j * grid.spacing());
                for (int i = 0; i < grid.nx(); i++)
                {
                    double x = Units.toBohr(grid.origin().x() + i * grid.spacing());
                    for (int mu = 0; mu < n; mu++)
                    {
                        chi[mu] = functions.get(mu).valueAt(x, y, z);
                    }

                    double sum = 0.0;
                    for (int mu = 0; mu < n; mu++)
                    {
                        double row = 0.0;
                        for (int nu = 0; nu < n; nu++)
                        {
                            row += p[mu][nu] * chi[nu];
                        }
                        sum += chi[mu] * row;
                    }
                    values[grid.indexOf(i, j, k)] = (float) sum;
                }
            }
        });
        return values;
    }

    /**
     * The deformation density: molecular density minus the free-atom densities at the same centres, in electrons per cubic bohr.
     *
     * @param centres atom positions in ångström, in the order of {@code atoms}
     * @param grid points in ångström
     * @param check called once per grid slice; may abort by throwing
     * @throws IllegalArgumentException if {@code atoms} and {@code centres} differ in size
     */
    public static float[] deformation(MolecularOrbitals orbitals, List<Vec3> centres, List<AtomicDensity> atoms, FieldGrid grid, Runnable check)
    {
        if (centres.size() != atoms.size())
        {
            throw new IllegalArgumentException("expected an atomic density for each of " + centres.size() + " centres, but got " + atoms.size());
        }

        float[] values = evaluate(orbitals, grid, check);
        IntStream.range(0, grid.nz()).parallel().forEach(k ->
        {
            check.run();
            double z = Units.toBohr(grid.origin().z() + k * grid.spacing());
            for (int j = 0; j < grid.ny(); j++)
            {
                double y = Units.toBohr(grid.origin().y() + j * grid.spacing());
                for (int i = 0; i < grid.nx(); i++)
                {
                    double x = Units.toBohr(grid.origin().x() + i * grid.spacing());
                    double free = 0.0;
                    for (int atom = 0; atom < atoms.size(); atom++)
                    {
                        Vec3 centre = centres.get(atom);
                        double dx = x - Units.toBohr(centre.x());
                        double dy = y - Units.toBohr(centre.y());
                        double dz = z - Units.toBohr(centre.z());
                        free += atoms.get(atom).at(Math.sqrt(dx * dx + dy * dy + dz * dz));
                    }
                    values[grid.indexOf(i, j, k)] -= (float) free;
                }
            }
        });
        return values;
    }

    /**
     * Minus the Laplacian of the density (positive where charge is concentrated), in electrons per bohr^5.
     *
     * @param grid points in ångström
     * @param check called once per grid slice; may abort by throwing
     */
    public static float[] negativeLaplacian(MolecularOrbitals orbitals, FieldGrid grid, Runnable check)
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

        float[] values = new float[grid.size()];
        IntStream.range(0, grid.nz()).parallel().forEach(k ->
        {
            check.run();
            double z = Units.toBohr(grid.origin().z() + k * grid.spacing());
            double[][] chi = new double[ContractedGaussian.DERIVATIVES][n];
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

                    // the Laplacian of the density is 2 (the sum over x, y and z of slope · P slope, plus (P value) · the Laplacian of each function)
                    double laplacian = 0.0;
                    for (int mu = 0; mu < n; mu++)
                    {
                        double value = 0.0;
                        double[] slope = new double[3];
                        for (int nu = 0; nu < n; nu++)
                        {
                            value += p[mu][nu] * chi[0][nu];
                            for (int a = 0; a < 3; a++)
                            {
                                slope[a] += p[mu][nu] * chi[1 + a][nu];
                            }
                        }
                        laplacian += 2.0 * (chi[1][mu] * slope[0] + chi[2][mu] * slope[1] + chi[3][mu] * slope[2] + value * (chi[4][mu] + chi[5][mu] + chi[6][mu]));
                    }
                    values[grid.indexOf(i, j, k)] = (float) -laplacian;
                }
            }
        });
        return values;
    }

    /**
     * The electron localisation function, {@code 1 / (1 + (D / D0)^2)} in [0, 1], with Pauli kinetic energy {@code D = tau - |grad rho|^2 / (4 rho)}
     * and uniform-gas value {@code D0}, both summed over spins.
     *
     * @param grid points in ångström
     * @param least density (electrons per cubic bohr) below which the result is set to zero, as the function tends to one in density tails
     * @param check called once per grid slice; may abort by throwing
     */
    public static float[] localisation(MolecularOrbitals orbitals, FieldGrid grid, double least, Runnable check)
    {
        List<ContractedGaussian> functions = orbitals.basis().functions();
        Matrix total = orbitals.density();
        Matrix difference = orbitals.spinDensity();
        int n = functions.size();
        double[][] up = new double[n][n];
        double[][] down = new double[n][n];
        for (int row = 0; row < n; row++)
        {
            for (int column = 0; column < n; column++)
            {
                up[row][column] = 0.5 * (total.get(row, column) + difference.get(row, column));
                down[row][column] = 0.5 * (total.get(row, column) - difference.get(row, column));
            }
        }

        float[] values = new float[grid.size()];
        IntStream.range(0, grid.nz()).parallel().forEach(k ->
        {
            check.run();
            double z = Units.toBohr(grid.origin().z() + k * grid.spacing());
            double[][] chi = new double[4][n];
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
                        for (int d = 0; d < 4; d++)
                        {
                            chi[d][mu] = at[d];
                        }
                    }

                    double[] spinUp = spinTerms(up, chi, n);
                    double[] spinDown = spinTerms(down, chi, n);
                    double rho = spinUp[0] + spinDown[0];
                    double pauli = 0.0;
                    double gas = 0.0;
                    for (double[] spin : new double[][]{spinUp, spinDown})
                    {
                        if (spin[0] > 1.0e-12)
                        {
                            pauli += spin[1] - spin[2] / (4.0 * spin[0]);
                            gas += UNIFORM_GAS * Math.pow(spin[0], 5.0 / 3.0);
                        }
                    }
                    double ratio = gas > 0.0 ? Math.max(0.0, pauli) / gas : 0.0;
                    values[grid.indexOf(i, j, k)] = rho < least ? 0.0f : (float) (1.0 / (1.0 + ratio * ratio));
                }
            }
        });
        return values;
    }

    /** Uniform-gas kinetic energy density per spin divided by rho^(5/3): {@code (3/5) (6 pi^2)^(2/3)}. */
    private static final double UNIFORM_GAS = 0.6 * Math.cbrt(36.0 * Math.PI * Math.PI * Math.PI * Math.PI);

    /**
     * One spin's density, kinetic energy density {@code sum P_ij grad chi_i . grad chi_j} and {@code |grad rho|^2}, in that order.
     *
     * @param chi basis function values at a point, then their x, y and z slopes
     */
    private static double[] spinTerms(double[][] p, double[][] chi, int n)
    {
        double rho = 0.0;
        double tau = 0.0;
        double[] gradient = new double[3];
        for (int mu = 0; mu < n; mu++)
        {
            double value = 0.0;
            double[] slope = new double[3];
            for (int nu = 0; nu < n; nu++)
            {
                value += p[mu][nu] * chi[0][nu];
                for (int a = 0; a < 3; a++)
                {
                    slope[a] += p[mu][nu] * chi[1 + a][nu];
                }
            }
            rho += chi[0][mu] * value;
            for (int a = 0; a < 3; a++)
            {
                gradient[a] += 2.0 * chi[1 + a][mu] * value;
                tau += chi[1 + a][mu] * slope[a];
            }
        }
        return new double[]{rho, tau, gradient[0] * gradient[0] + gradient[1] * gradient[1] + gradient[2] * gradient[2]};
    }

    /**
     * The electrostatic potential on a planar grid, in hartree per elementary charge (first axis fastest).
     *
     * @param origin plane corner in ångström
     * @param stepU step along the first axis in ångström
     * @param stepV step along the second axis in ångström
     * @param check called once per row; may abort by throwing
     */
    public static float[] potentialOnPlane(MolecularOrbitals orbitals, Vec3 origin, Vec3 stepU, Vec3 stepV, int width, int height, Runnable check)
    {
        ElectrostaticPotential potential = new ElectrostaticPotential(orbitals.basis().functions(), orbitals.density(), orbitals.nuclei());
        float[] values = new float[width * height];
        IntStream.range(0, height).parallel().forEach(row ->
        {
            check.run();
            for (int column = 0; column < width; column++)
            {
                double x = Units.toBohr(origin.x() + column * stepU.x() + row * stepV.x());
                double y = Units.toBohr(origin.y() + column * stepU.y() + row * stepV.y());
                double z = Units.toBohr(origin.z() + column * stepU.z() + row * stepV.z());
                values[row * width + column] = (float) potential.at(x, y, z);
            }
        });
        return values;
    }

    /**
     * The electrostatic potential, in hartree per elementary charge, at grid points whose density lies in [least, most]; NaN elsewhere.
     *
     * @param grid points in ångström
     * @param density density per point as from {@link #evaluate}, in electrons per cubic bohr
     * @param check called once per grid slice; may abort by throwing
     * @throws IllegalArgumentException if {@code density} does not match the grid size
     */
    public static float[] potential(MolecularOrbitals orbitals, FieldGrid grid, float[] density, double least, double most, Runnable check)
    {
        if (density.length != grid.size())
        {
            throw new IllegalArgumentException("expected a density for each of " + grid.size() + " points, but got " + density.length);
        }

        ElectrostaticPotential potential = new ElectrostaticPotential(orbitals.basis().functions(), orbitals.density(), orbitals.nuclei());
        float[] values = new float[grid.size()];
        IntStream.range(0, grid.nz()).parallel().forEach(k ->
        {
            check.run();
            double z = Units.toBohr(grid.origin().z() + k * grid.spacing());
            for (int j = 0; j < grid.ny(); j++)
            {
                double y = Units.toBohr(grid.origin().y() + j * grid.spacing());
                for (int i = 0; i < grid.nx(); i++)
                {
                    int at = grid.indexOf(i, j, k);
                    values[at] = density[at] >= least && density[at] <= most
                            ? (float) potential.at(Units.toBohr(grid.origin().x() + i * grid.spacing()), y, z)
                            : Float.NaN;
                }
            }
        });
        return values;
    }
}
