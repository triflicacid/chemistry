package com.ruben.chemistry.render;

import com.ruben.chemistry.core.Chirality;

import java.util.List;
import java.util.Optional;

/**
 * Reads the tetrahedral parity shown by a stereocentre's drawn ligands.
 * <p>
 * Uses signed volume in a right-handed system with the page as the {@code xy} plane and {@code z} towards the viewer,
 * where {@link Chirality#ANTICLOCKWISE} is negative volume viewed from the first ligand.
 */
final class Parity
{
    /** The out-of-plane distance of a wedge or hash, in bond lengths. */
    static final double STEREO_DEPTH = 0.5;

    /** The number of ligands in a tetrahedral parity. */
    static final int LIGANDS = 4;

    /** The smallest volume that determines a parity. */
    private static final double FLAT = 1e-9;

    private Parity()
    {
    }

    /** The ligand's signed distance from the page. */
    static double depthOf(BondStyle style)
    {
        return switch (style)
        {
            case PLAIN -> 0;
            case WEDGE -> STEREO_DEPTH;
            case HASH -> -STEREO_DEPTH;
        };
    }

    /**
     * Reads the parity shown by four ligands, or empty if the arrangement is too nearly flat.
     *
     * @param ligands positions in declared parity order
     * @param depths signed distances from the page, in the same order
     */
    static Optional<Chirality> read(Point centre, List<Point> ligands, double[] depths)
    {
        double volume = signedVolume(centre, ligands, depths);
        if (Math.abs(volume) <= FLAT)
        {
            return Optional.empty();
        }
        return Optional.of(volume < 0 ? Chirality.ANTICLOCKWISE : Chirality.CLOCKWISE);
    }

    /**
     * The signed volume spanned by four ligands, measured from the first.
     *
     * @param ligands positions in declared parity order
     * @param depths signed distances from the page, in the same order
     * @throws IllegalArgumentException if there are not exactly four ligands and depths
     */
    static double signedVolume(Point centre, List<Point> ligands, double[] depths)
    {
        if (ligands.size() != LIGANDS || depths.length != LIGANDS)
        {
            throw new IllegalArgumentException("A tetrahedral parity needs " + LIGANDS
                    + " ligands, but was given " + ligands.size() + " positions and " + depths.length + " depths");
        }

        double[][] offsets = new double[LIGANDS][];
        for (int ligand = 0; ligand < LIGANDS; ligand++)
        {
            Point position = ligands.get(ligand);
            offsets[ligand] = new double[] {position.x() - centre.x(), position.y() - centre.y(), depths[ligand]};
        }

        // measure the volume from the first ligand
        double[] first = difference(offsets[1], offsets[0]);
        double[] second = difference(offsets[2], offsets[0]);
        double[] third = difference(offsets[3], offsets[0]);
        return dot(first, cross(second, third));
    }

    private static double[] difference(double[] from, double[] subtrahend)
    {
        return new double[] {from[0] - subtrahend[0], from[1] - subtrahend[1], from[2] - subtrahend[2]};
    }

    private static double[] cross(double[] first, double[] second)
    {
        return new double[] {
                first[1] * second[2] - first[2] * second[1],
                first[2] * second[0] - first[0] * second[2],
                first[0] * second[1] - first[1] * second[0]};
    }

    private static double dot(double[] first, double[] second)
    {
        return first[0] * second[0] + first[1] * second[1] + first[2] * second[2];
    }
}