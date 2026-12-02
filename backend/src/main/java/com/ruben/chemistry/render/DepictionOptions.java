package com.ruben.chemistry.render;

import com.ruben.chemistry.render.rings.RingRefinement;

/**
 * Settings for a {@link MoleculeLayout}.
 *
 * @param hydrogens ignored by {@link DepictionStyle#SKELETAL}
 * @param projectCages whether a ring system that cannot be drawn flat is drawn as a view of its 3D structure
 * @param ringRefinement how hard ring systems and their branches are worked on to avoid collisions
 * @param ringRanking which of a ring system's drawings to use, from 0 for the best; a system with fewer uses its last
 * @param depthBonds whether a 3D view draws bonds towards or away from the viewer as wedges and hashes
 */
public record DepictionOptions(DepictionStyle style, ChainGeometry chainGeometry, HydrogenStyle hydrogens, boolean projectCages, RingRefinement ringRefinement, int ringRanking, boolean depthBonds)
{
    public DepictionOptions
    {
        if (ringRanking < 0)
        {
            throw new IllegalArgumentException("Ring ranking cannot be negative, but was " + ringRanking);
        }
    }

    public DepictionOptions(DepictionStyle style, ChainGeometry chainGeometry, HydrogenStyle hydrogens)
    {
        this(style, chainGeometry, hydrogens, true, RingRefinement.STANDARD, 0, false);
    }

    /** A straight-chain layout drawing every hydrogen. */
    public static DepictionOptions defaults()
    {
        return new DepictionOptions(DepictionStyle.EXPLICIT, ChainGeometry.STRAIGHT, HydrogenStyle.SEPARATE);
    }

    /** A skeletal layout where carbons are vertices. */
    public static DepictionOptions skeletal()
    {
        return new DepictionOptions(DepictionStyle.SKELETAL, ChainGeometry.ZIGZAG, HydrogenStyle.CONDENSED);
    }

    /** How hydrogens are drawn once the style is applied. */
    public HydrogenStyle effectiveHydrogens()
    {
        return style == DepictionStyle.SKELETAL ? HydrogenStyle.CONDENSED : hydrogens;
    }

    public DepictionOptions withStyle(DepictionStyle style)
    {
        return new DepictionOptions(style, chainGeometry, hydrogens, projectCages, ringRefinement, ringRanking, depthBonds);
    }

    public DepictionOptions withChainGeometry(ChainGeometry chainGeometry)
    {
        return new DepictionOptions(style, chainGeometry, hydrogens, projectCages, ringRefinement, ringRanking, depthBonds);
    }

    public DepictionOptions withHydrogens(HydrogenStyle hydrogens)
    {
        return new DepictionOptions(style, chainGeometry, hydrogens, projectCages, ringRefinement, ringRanking, depthBonds);
    }

    public DepictionOptions withProjectCages(boolean projectCages)
    {
        return new DepictionOptions(style, chainGeometry, hydrogens, projectCages, ringRefinement, ringRanking, depthBonds);
    }

    public DepictionOptions withRingRefinement(RingRefinement ringRefinement)
    {
        return new DepictionOptions(style, chainGeometry, hydrogens, projectCages, ringRefinement, ringRanking, depthBonds);
    }

    public DepictionOptions withRingRanking(int ringRanking)
    {
        return new DepictionOptions(style, chainGeometry, hydrogens, projectCages, ringRefinement, ringRanking, depthBonds);
    }

    public DepictionOptions withDepthBonds(boolean depthBonds)
    {
        return new DepictionOptions(style, chainGeometry, hydrogens, projectCages, ringRefinement, ringRanking, depthBonds);
    }
}
