package com.ruben.chemistry.quantum.field;

import com.ruben.chemistry.quantum.Units;
import com.ruben.chemistry.space.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Splits the electron localisation function into its basins.
 */
public final class ElfBasins
{
    /** Covalent-radius multiple within which an atom is attached to a basin maximum. */
    private static final double ATTACHED = 1.35;

    /** Covalent radius (ångström) below which an atom counts as hydrogen. */
    private static final double HYDROGEN = 0.4;

    /** Multiple of the covalent-radii sum within which a hydrogen is bonded to an atom. */
    private static final double BONDED = 1.3;

    private ElfBasins()
    {
    }

    /**
     * One ELF basin.
     *
     * @param attractor position of the maximum in ångström
     * @param population electron count
     * @param atoms indices of the attached atoms, in the order of the partition's centres
     */
    public record Basin(int id, Vec3 attractor, double elf, double population, List<Integer> atoms)
    {
        /** Lone pair, bond, multicentre bond, or unattached, by how many atoms claim the basin. */
        public String kind()
        {
            return switch (atoms.size())
            {
                case 0 -> "unattached";
                case 1 -> "lone pair";
                case 2 -> "bond";
                default -> "multicentre bond";
            };
        }
    }

    /**
     * The basins of an ELF grid.
     *
     * @param labels basin id per point (x fastest, then y, then z), or zero for none
     * @param basins basins ordered from most localised
     */
    public record Partition(float[] labels, List<Basin> basins)
    {
    }

    /**
     * Partitions the ELF into basins.
     *
     * @param elf ELF per point (x fastest, then y, then z); zero where not computed
     * @param density electron density per point, in electrons per cubic bohr
     * @param grid points in ångström
     * @param centres atom positions in ångström
     * @param radii covalent radius per atom in ångström
     * @param least minimum ELF at a maximum for it to count as a basin
     * @param smallest minimum population, to discard near-empty tail maxima
     * @param persistence minimum height of a maximum above its lowest pass to a higher maximum; lower ones merge into it
     * @throws IllegalArgumentException if array sizes do not match the grid or atoms
     */
    public static Partition partition(float[] elf, float[] density, FieldGrid grid, List<Vec3> centres, List<Double> radii, double least, double smallest, double persistence)
    {
        int size = grid.size();
        if (elf.length != size || density.length != size)
        {
            throw new IllegalArgumentException("expected " + size + " values for the grid, but got " + elf.length + " and " + density.length);
        }
        if (centres.size() != radii.size())
        {
            throw new IllegalArgumentException("expected a radius for each of " + centres.size() + " atoms, but got " + radii.size());
        }

        int[] root = ascend(elf, grid);
        Map<Integer, Integer> group = join(elf, grid, root, persistence);

        // maxima that survive merging, most localised first
        List<Integer> maxima = new ArrayList<>(new java.util.LinkedHashSet<>(group.values()));
        maxima.removeIf(top -> elf[top] < least);
        maxima.sort(Comparator.comparingDouble((Integer top) -> -elf[top]).thenComparingInt(top -> top));
        Map<Integer, Integer> number = new HashMap<>();
        for (int i = 0; i < maxima.size(); i++)
        {
            number.put(maxima.get(i), i + 1);
        }

        float[] labels = new float[size];
        double[] electrons = new double[maxima.size() + 1];
        double volume = Math.pow(Units.toBohr(grid.spacing()), 3);
        for (int at = 0; at < size; at++)
        {
            if (root[at] < 0)
            {
                continue;
            }
            Integer id = number.get(group.get(root[at]));
            if (id != null)
            {
                labels[at] = id;
                electrons[id] += density[at] * volume;
            }
        }

        List<Basin> basins = new ArrayList<>();
        int kept = 0;
        int[] renumber = new int[maxima.size() + 1];
        for (int top : maxima)
        {
            int id = number.get(top);
            if (electrons[id] < smallest)
            {
                continue;
            }
            renumber[id] = ++kept;
            int i = top % grid.nx();
            int j = (top / grid.nx()) % grid.ny();
            int k = top / (grid.nx() * grid.ny());
            Vec3 attractor = grid.pointAt(i, j, k);
            List<Integer> atoms = new ArrayList<>();
            for (int atom = 0; atom < centres.size(); atom++)
            {
                Vec3 centre = centres.get(atom);
                double distance = distanceBetween(attractor, centre);
                if (distance <= ATTACHED * radii.get(atom))
                {
                    atoms.add(atom);
                }
            }
            // a basin on a hydrogen is a bond: hydrogen has no core to hold an unshared pair
            if (atoms.size() == 1 && radii.get(atoms.getFirst()) < HYDROGEN)
            {
                int hydrogen = atoms.getFirst();
                int partner = -1;
                double nearest = Double.MAX_VALUE;
                for (int atom = 0; atom < centres.size(); atom++)
                {
                    double distance = distanceBetween(centres.get(hydrogen), centres.get(atom));
                    if (atom != hydrogen && distance <= BONDED * (radii.get(hydrogen) + radii.get(atom)) && distance < nearest)
                    {
                        nearest = distance;
                        partner = atom;
                    }
                }
                if (partner >= 0)
                {
                    atoms.add(partner);
                }
            }
            basins.add(new Basin(renumber[id], attractor, elf[top], electrons[id], atoms));
        }
        // dropped basins' points get label zero; remaining basins are renumbered from one
        for (int at = 0; at < size; at++)
        {
            labels[at] = labels[at] == 0 ? 0 : renumber[(int) labels[at]];
        }
        return new Partition(labels, basins);
    }

    private static double distanceBetween(Vec3 a, Vec3 b)
    {
        return Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2));
    }

    /** Steepest-ascent maximum index for each point (26 neighbours), or -1 where the ELF is zero. */
    private static int[] ascend(float[] elf, FieldGrid grid)
    {
        int size = grid.size();
        int[] next = new int[size];
        for (int k = 0; k < grid.nz(); k++)
        {
            for (int j = 0; j < grid.ny(); j++)
            {
                for (int i = 0; i < grid.nx(); i++)
                {
                    int at = grid.indexOf(i, j, k);
                    if (!(elf[at] > 0.0f))
                    {
                        next[at] = -1;
                        continue;
                    }
                    int best = at;
                    for (int dk = -1; dk <= 1; dk++)
                    {
                        for (int dj = -1; dj <= 1; dj++)
                        {
                            for (int di = -1; di <= 1; di++)
                            {
                                int ni = i + di;
                                int nj = j + dj;
                                int nk = k + dk;
                                if (ni < 0 || nj < 0 || nk < 0 || ni >= grid.nx() || nj >= grid.ny() || nk >= grid.nz())
                                {
                                    continue;
                                }
                                int other = grid.indexOf(ni, nj, nk);
                                // ties go to the later point so each plateau climbs to one maximum
                                if (elf[other] > elf[best] || (elf[other] == elf[best] && other > best))
                                {
                                    best = other;
                                }
                            }
                        }
                    }
                    next[at] = best;
                }
            }
        }

        int[] root = new int[size];
        Arrays.fill(root, -2);
        int[] path = new int[size];
        for (int start = 0; start < size; start++)
        {
            if (root[start] != -2)
            {
                continue;
            }
            int length = 0;
            int at = start;
            int found;
            while (true)
            {
                if (root[at] != -2)
                {
                    found = root[at];
                    break;
                }
                if (next[at] < 0)
                {
                    found = -1;
                    break;
                }
                if (next[at] == at)
                {
                    found = at;
                    break;
                }
                path[length++] = at;
                at = next[at];
            }
            root[at] = found;
            for (int i = 0; i < length; i++)
            {
                root[path[i]] = found;
            }
        }
        return root;
    }

    /**
     * Merges maxima whose height above the lowest pass to a higher maximum is under {@code persistence}.
     *
     * @param root maximum each point climbs to, or -1
     * @return each maximum mapped to the highest maximum of its merged group
     */
    private static Map<Integer, Integer> join(float[] elf, FieldGrid grid, int[] root, double persistence)
    {
        // lowest pass between neighbouring basins = highest value along their boundary, taking the lower side of each step
        Map<Long, Float> pass = new HashMap<>();
        int[][] steps = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
        for (int k = 0; k < grid.nz(); k++)
        {
            for (int j = 0; j < grid.ny(); j++)
            {
                for (int i = 0; i < grid.nx(); i++)
                {
                    int at = grid.indexOf(i, j, k);
                    if (root[at] < 0)
                    {
                        continue;
                    }
                    for (int[] step : steps)
                    {
                        int ni = i + step[0];
                        int nj = j + step[1];
                        int nk = k + step[2];
                        if (ni >= grid.nx() || nj >= grid.ny() || nk >= grid.nz())
                        {
                            continue;
                        }
                        int other = grid.indexOf(ni, nj, nk);
                        if (root[other] < 0 || root[other] == root[at])
                        {
                            continue;
                        }
                        long key = ((long) Math.min(root[at], root[other]) << 32) | Math.max(root[at], root[other]);
                        float level = Math.min(elf[at], elf[other]);
                        pass.merge(key, level, Math::max);
                    }
                }
            }
        }

        Map<Integer, Integer> parent = new HashMap<>();
        for (int top : root)
        {
            if (top >= 0)
            {
                parent.put(top, top);
            }
        }
        List<Map.Entry<Long, Float>> passes = new ArrayList<>(pass.entrySet());
        passes.sort(Map.Entry.<Long, Float>comparingByValue().reversed());
        for (Map.Entry<Long, Float> entry : passes)
        {
            int a = find(parent, (int) (entry.getKey() >> 32));
            int b = find(parent, (int) (entry.getKey() & 0xffffffffL));
            if (a == b)
            {
                continue;
            }
            double lower = Math.min(elf[a], elf[b]);
            if (lower - entry.getValue() < persistence)
            {
                // the higher maximum represents the group
                if (elf[a] > elf[b] || (elf[a] == elf[b] && a > b))
                {
                    parent.put(b, a);
                }
                else
                {
                    parent.put(a, b);
                }
            }
        }

        Map<Integer, Integer> group = new HashMap<>();
        for (int top : parent.keySet())
        {
            group.put(top, find(parent, top));
        }
        return group;
    }

    private static int find(Map<Integer, Integer> parent, int top)
    {
        int at = top;
        while (parent.get(at) != at)
        {
            at = parent.get(at);
        }
        int walk = top;
        while (parent.get(walk) != at)
        {
            int up = parent.get(walk);
            parent.put(walk, at);
            walk = up;
        }
        return at;
    }
}
