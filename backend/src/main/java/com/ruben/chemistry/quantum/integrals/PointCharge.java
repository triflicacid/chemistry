package com.ruben.chemistry.quantum.integrals;

import com.ruben.chemistry.space.Vec3;

/**
 * A nucleus treated as a point charge.
 *
 * @param position in bohr
 * @param charge the effective nuclear charge the valence electrons see
 */
public record PointCharge(Vec3 position, double charge)
{
}
