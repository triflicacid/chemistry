package com.ruben.chemistry.render.rings;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.render.Point;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Draws ring systems by placing their rings, then redrawing a system that collides with itself; drawings are cached. */
public final class RingDrawer
{
    private final RingEffort effort;
    private final Map<List<List<Identity>>, List<Map<Atom, Point>>> found = new HashMap<>();

    public RingDrawer(RingEffort effort)
    {
        this.effort = Objects.requireNonNull(effort, "effort");
    }

    /**
     * Draws one connected ring system, giving each drawing's atom positions, best first.
     *
     * @param rings each ring as its atoms in the order they are joined around it
     */
    public List<Map<Atom, Point>> draw(List<List<Atom>> rings)
    {
        List<List<Identity>> key = rings.stream().map(ring -> ring.stream().map(Identity::new).toList()).toList();
        return found.computeIfAbsent(key, ignored -> RingEnergyMinimiser.improve(rings, PolygonRingPlacer.place(rings), effort));
    }

    private record Identity(Atom atom)
    {
        @Override
        public boolean equals(Object other)
        {
            return other instanceof Identity identity && identity.atom == atom;
        }

        @Override
        public int hashCode()
        {
            return System.identityHashCode(atom);
        }
    }
}
