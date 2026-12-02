package com.ruben.chemistry.render;

import java.util.List;
import java.util.Objects;

/**
 * One ring of a {@link Depiction}.
 *
 * @param atoms atom indices in the order they are joined around the ring
 * @param circle whether the ring is drawn with a circle inside, as an aromatic ring is in a skeletal drawing
 */
public record RingPlacement(List<Integer> atoms, boolean circle)
{
}
