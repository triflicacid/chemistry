package com.ruben.chemistry.server.molecule;

import com.ruben.chemistry.space.Pose;
import com.ruben.chemistry.space.Structure3D;

import java.util.Set;

/**
 * What an editing session keeps with a molecule when it saves.
 *
 * @param structure the most recent 3D structure, or {@code null} if none has been made
 * @param lockedSites the locked sites of {@code structure}, by position in the structure
 * @param pose where the molecule sits in its scene; the structure's own coordinates are unaffected
 * @param camera the camera, or {@code null} if never set
 */
public record StudioSnapshot(Structure3D structure, Set<Integer> lockedSites, Pose pose, Camera camera)
{
    /** A molecule no session has saved anything for. */
    public static final StudioSnapshot EMPTY = new StudioSnapshot(null, Set.of(), Pose.IDENTITY, null);

    public StudioSnapshot
    {
        lockedSites = Set.copyOf(lockedSites);
    }

    /** Returns a copy with the structure replaced. */
    public StudioSnapshot withStructure(Structure3D structure)
    {
        return new StudioSnapshot(structure, lockedSites, pose, camera);
    }
}
