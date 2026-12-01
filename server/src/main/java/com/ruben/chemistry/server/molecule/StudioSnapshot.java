package com.ruben.chemistry.server.molecule;

import com.ruben.chemistry.space.Pose;
import com.ruben.chemistry.space.Structure3D;

import java.util.Set;

/**
 * What an editing session saves with a molecule.
 *
 * @param structure the latest 3D structure, or {@code null} if none
 * @param lockedSites locked sites, by position in {@code structure}
 * @param camera the camera, or {@code null} if never set
 */
public record StudioSnapshot(Structure3D structure, Set<Integer> lockedSites, Pose pose, Camera camera)
{
    /** The snapshot of a molecule with nothing saved. */
    public static final StudioSnapshot EMPTY = new StudioSnapshot(null, Set.of(), Pose.IDENTITY, null);

    public StudioSnapshot
    {
        lockedSites = Set.copyOf(lockedSites);
    }

    public StudioSnapshot withStructure(Structure3D structure)
    {
        return new StudioSnapshot(structure, lockedSites, pose, camera);
    }
}
