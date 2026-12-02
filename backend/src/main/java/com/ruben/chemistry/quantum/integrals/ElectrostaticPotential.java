package com.ruben.chemistry.quantum.integrals;

import com.ruben.chemistry.quantum.basis.ContractedGaussian;
import com.ruben.chemistry.quantum.linalg.Matrix;

import java.util.ArrayList;
import java.util.List;

/**
 * The electrostatic potential of a molecule.
 * <p>
 * Each pair of basis functions, weighted by the density between them, is a Gaussian charge cloud summed from Hermite Gaussians,
 * whose contribution at a point is the Hermite Coulomb integral also used for nuclear attraction.
 */
public final class ElectrostaticPotential
{
    /** A cloud's share below this is left out, far below anything visible. */
    private static final double NEGLIGIBLE = 1.0e-13;

    /** How close to a nucleus a point may be, in bohr, before the potential is taken as undefined. */
    private static final double AT_NUCLEUS = 1.0e-6;

    /**
     * One charge cloud: the Hermite Gaussian expansion of a product of two primitives, weighted by the density between their functions.
     *
     * @param exponent the total exponent of the pair
     * @param centre in bohr
     * @param order the largest sum of the three Hermite indices
     * @param coefficients the weight of each Hermite Gaussian times the factor turning the Hermite Coulomb integral into the cloud integral,
     *     at {@code (t * size + u) * size + v} with {@code size = order + 1}
     */
    private record Cloud(double exponent, double[] centre, int order, double[] coefficients)
    {
    }

    private final List<Cloud> clouds = new ArrayList<>();
    private final List<PointCharge> nuclei;

    /**
     * Builds the clouds from a density matrix over the basis.
     *
     * @param basis placed on the molecule, in bohr
     * @param nuclei the point charges the electrons see, in bohr
     * @throws IllegalArgumentException if the density matrix is not as large as the basis
     */
    public ElectrostaticPotential(List<ContractedGaussian> basis, Matrix density, List<PointCharge> nuclei)
    {
        if (density.rows() != basis.size() || density.columns() != basis.size())
        {
            throw new IllegalArgumentException("a density matrix of " + density.rows() + " by " + density.columns() + " does not fit " + basis.size() + " basis functions");
        }

        this.nuclei = List.copyOf(nuclei);
        for (int a = 0; a < basis.size(); a++)
        {
            for (int b = a; b < basis.size(); b++)
            {
                // the pair is counted once in each order, so off the diagonal it counts twice
                double weight = density.get(a, b) * (a == b ? 1.0 : 2.0);
                add(basis.get(a), basis.get(b), weight);
            }
        }
    }

    /** Adds the clouds of two basis functions, weighted by the density between them. */
    private void add(ContractedGaussian a, ContractedGaussian b, double weight)
    {
        for (int i = 0; i < a.size(); i++)
        {
            for (int j = 0; j < b.size(); j++)
            {
                double share = weight * a.coefficient(i) * b.coefficient(j);
                HermitePair pair = HermitePair.of(a, i, b, j);
                double factor = share * 2.0 * Math.PI / pair.exponent();
                if (Math.abs(factor) * pair.magnitude() < NEGLIGIBLE)
                {
                    continue;
                }

                double[][] expansion = pair.expansion();
                int size = pair.order() + 1;
                double[] coefficients = new double[size * size * size];
                for (int t = 0; t < expansion[0].length; t++)
                {
                    for (int u = 0; u < expansion[1].length; u++)
                    {
                        for (int v = 0; v < expansion[2].length; v++)
                        {
                            coefficients[(t * size + u) * size + v] = factor * expansion[0][t] * expansion[1][u] * expansion[2][v];
                        }
                    }
                }
                clouds.add(new Cloud(pair.exponent(), pair.centre(), pair.order(), coefficients));
            }
        }
    }

    /** Returns how many charge clouds a point's potential is summed over. */
    public int clouds()
    {
        return clouds.size();
    }

    /**
     * Returns the potential at a point in bohr, in hartree per elementary charge, positive where a positive charge would be repelled.
     * Undefined at a nucleus, where it is infinite.
     */
    public double at(double x, double y, double z)
    {
        double electrons = 0.0;
        for (Cloud cloud : clouds)
        {
            double[] r = HermiteCoulomb.flat(cloud.order(), cloud.exponent(), cloud.centre()[0] - x, cloud.centre()[1] - y, cloud.centre()[2] - z);
            double[] coefficients = cloud.coefficients();
            int size = cloud.order() + 1;
            for (int t = 0; t < size; t++)
            {
                for (int u = 0; u + t < size; u++)
                {
                    for (int v = 0; v + u + t < size; v++)
                    {
                        int i = (t * size + u) * size + v;
                        electrons += coefficients[i] * r[i];
                    }
                }
            }
        }

        double nuclear = 0.0;
        for (PointCharge nucleus : nuclei)
        {
            double distance = Math.sqrt(Math.pow(nucleus.position().x() - x, 2) + Math.pow(nucleus.position().y() - y, 2) + Math.pow(nucleus.position().z() - z, 2));
            if (distance > AT_NUCLEUS)
            {
                nuclear += nucleus.charge() / distance;
            }
        }
        return nuclear - electrons;
    }
}
