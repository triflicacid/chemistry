package com.ruben.chemistry.quantum.field;

import com.ruben.chemistry.quantum.basis.BasisLibrary;
import com.ruben.chemistry.quantum.basis.ContractedGaussian;
import com.ruben.chemistry.quantum.linalg.Matrix;
import com.ruben.chemistry.quantum.population.RhfMullikenCharges;
import com.ruben.chemistry.quantum.population.UhfMullikenCharges;
import com.ruben.chemistry.quantum.scf.ScfSettings;
import com.ruben.chemistry.space.Structure3D;
import com.ruben.chemistry.space.Vec3;

import java.util.List;
import java.util.stream.IntStream;

/**
 * The electron density of a free atom.
 */
public final class AtomicDensity
{
    /** Maximum valence electron count for a reference atom (main-group s and p shells). */
    private static final int MOST_VALENCE_ELECTRONS = 8;

    /** Radial spacing of the averaged table, in bohr. */
    private static final double STEP = 0.02;

    /** Radius in bohr beyond which the density is taken as zero. */
    private static final double REACH = 14.0;

    /** Gauss-Legendre points over cos(theta); exact for p-shell angular shapes. */
    private static final int POLAR_POINTS = 10;

    /** Evenly spaced points around the axis. */
    private static final int AZIMUTHAL_POINTS = 12;

    private final double[] table;

    private AtomicDensity(double[] table)
    {
        this.table = table;
    }

    /**
     * The spherically averaged density of the free main-group atom.
     *
     * @throws IllegalArgumentException if the element is missing from the library, is not main-group, or fails to converge
     */
    public static AtomicDensity of(String element, BasisLibrary library)
    {
        int valence = library.element(element).effectiveNuclearCharge();
        int multiplicity = groundStateMultiplicity(element, valence);
        Structure3D atom = new Structure3D(
                List.of(new Structure3D.Site(0, element, 0, 0, false, 0)),
                List.of(),
                List.of(new Structure3D.Conformer(0.0, List.of(Vec3.ZERO))));

        MolecularOrbitals orbitals;
        try
        {
            orbitals = multiplicity == 1
                    ? MolecularOrbitals.of(new RhfMullikenCharges(library).run(atom, 0))
                    : MolecularOrbitals.of(new UhfMullikenCharges(library, multiplicity, ScfSettings.defaults()).run(atom, 0));
        }
        catch (IllegalStateException unconverged)
        {
            throw new IllegalArgumentException("The free " + element + " atom could not be calculated: " + unconverged.getMessage(), unconverged);
        }
        return average(orbitals);
    }

    /**
     * The Hund's-rule ground-state spin multiplicity for an s/p-shell valence count.
     *
     * @param valence explicitly treated electrons in the shell
     * @throws IllegalArgumentException if there are no valence electrons or more than a filled s and p shell holds
     */
    static int groundStateMultiplicity(String element, int valence)
    {
        if (valence < 1 || valence > MOST_VALENCE_ELECTRONS)
        {
            throw new IllegalArgumentException("The deformation density has no reference atom for " + element + ", which has " + valence
                    + " valence electrons; it is made only for atoms whose valence electrons fill an s and a p shell");
        }
        int unpaired = switch (valence)
        {
            case 1, 3, 7 -> 1;
            case 4, 6 -> 2;
            case 5 -> 3;
            default -> 0;
        };
        return unpaired + 1;
    }

    /**
     * The density in electrons per cubic bohr at a distance in bohr; zero beyond the tabulated reach.
     */
    public double at(double distance)
    {
        double place = distance / STEP;
        int below = (int) place;
        if (below < 0 || below >= table.length - 1)
        {
            return 0.0;
        }
        double fraction = place - below;
        return table[below] * (1.0 - fraction) + table[below + 1] * fraction;
    }

    /** Averages the atom's density over all directions. */
    private static AtomicDensity average(MolecularOrbitals orbitals)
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
        Vec3 centre = orbitals.nuclei().getFirst().position();

        double[][] quadrature = gaussLegendre(POLAR_POINTS);
        int radii = (int) Math.round(REACH / STEP) + 1;
        double[] table = new double[radii];
        IntStream.range(0, radii).parallel().forEach(i ->
        {
            double radius = i * STEP;
            double[] chi = new double[n];
            double total = 0.0;
            for (int polar = 0; polar < POLAR_POINTS; polar++)
            {
                double cosine = quadrature[0][polar];
                double sine = Math.sqrt(1.0 - cosine * cosine);
                for (int azimuth = 0; azimuth < AZIMUTHAL_POINTS; azimuth++)
                {
                    double angle = 2.0 * Math.PI * azimuth / AZIMUTHAL_POINTS;
                    double x = centre.x() + radius * sine * Math.cos(angle);
                    double y = centre.y() + radius * sine * Math.sin(angle);
                    double z = centre.z() + radius * cosine;
                    for (int mu = 0; mu < n; mu++)
                    {
                        chi[mu] = functions.get(mu).valueAt(x, y, z);
                    }
                    double rho = 0.0;
                    for (int mu = 0; mu < n; mu++)
                    {
                        double row = 0.0;
                        for (int nu = 0; nu < n; nu++)
                        {
                            row += p[mu][nu] * chi[nu];
                        }
                        rho += chi[mu] * row;
                    }
                    total += quadrature[1][polar] * rho;
                }
            }
            // polar weights sum to 2; azimuthal points are equally weighted
            table[i] = total / (2.0 * AZIMUTHAL_POINTS);
        });
        return new AtomicDensity(table);
    }

    /** Gauss-Legendre nodes then weights on [-1, 1] for {@code count} points. */
    static double[][] gaussLegendre(int count)
    {
        double[] nodes = new double[count];
        double[] weights = new double[count];
        for (int i = 0; i < (count + 1) / 2; i++)
        {
            // initial root guess for Newton's method
            double x = Math.cos(Math.PI * (i + 0.75) / (count + 0.5));
            double derivative = 1.0;
            for (int iteration = 0; iteration < 100; iteration++)
            {
                double previous = 1.0;
                double current = x;
                for (int degree = 2; degree <= count; degree++)
                {
                    double next = ((2.0 * degree - 1.0) * x * current - (degree - 1.0) * previous) / degree;
                    previous = current;
                    current = next;
                }
                derivative = count * (x * current - previous) / (x * x - 1.0);
                double step = current / derivative;
                x -= step;
                if (Math.abs(step) < 1.0e-15)
                {
                    break;
                }
            }
            nodes[i] = -x;
            nodes[count - 1 - i] = x;
            weights[i] = 2.0 / ((1.0 - x * x) * derivative * derivative);
            weights[count - 1 - i] = weights[i];
        }
        return new double[][]{nodes, weights};
    }
}
