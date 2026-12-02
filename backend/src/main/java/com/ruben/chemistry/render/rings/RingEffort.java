package com.ruben.chemistry.render.rings;

/**
 * What a {@link RingDrawer} is asked to do.
 *
 * @param projectCages whether a system that cannot be drawn flat may be drawn as a view of its 3D structure
 * @param wanted how many different drawings of each system are wanted, counting the best
 */
public record RingEffort(boolean projectCages, RingRefinement refinement, int wanted)
{
}
