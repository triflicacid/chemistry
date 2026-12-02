package com.ruben.chemistry.render.rings;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.render.AngleFan;
import com.ruben.chemistry.render.Point;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Places the rings of one ring system, each as a regular polygon. */
final class PolygonRingPlacer
{
    /** The length below which a length counts as nothing. */
    private static final double EPSILON = 1e-9;

    /** The halvings of the arc search, which is far finer than any screen. */
    private static final int BISECTIONS = 60;

    private final List<List<Atom>> rings;
    private final Map<Atom, Point> positions = new IdentityHashMap<>();
    private final Point[] centres;

    private PolygonRingPlacer(List<List<Atom>> rings)
    {
        this.rings = rings;
        this.centres = new Point[rings.size()];
    }

    /**
     * Places every atom of one connected system with bonds a bond length long, though bridged or caged rings may overlap.
     *
     * @param rings each ring as its atoms in the order they are joined around it
     */
    static Map<Atom, Point> place(List<List<Atom>> rings)
    {
        PolygonRingPlacer placer = new PolygonRingPlacer(rings);
        placer.build();
        return placer.positions;
    }

    /** Places every ring, most-anchored first. */
    private void build()
    {
        placeFirst(0);
        while (true)
        {
            // take the ring sharing most atoms with what is drawn, so it builds on as much as possible
            int next = -1;
            int most = 0;
            for (int ring = 0; ring < rings.size(); ring++)
            {
                if (centres[ring] == null)
                {
                    int shared = sharedWithPlaced(ring);
                    if (shared > most)
                    {
                        most = shared;
                        next = ring;
                    }
                }
            }
            if (next < 0)
            {
                return;
            }
            placeAttached(next);
        }
    }

    /** How many of a ring's atoms are already placed. */
    private int sharedWithPlaced(int ring)
    {
        int shared = 0;
        for (Atom atom : rings.get(ring))
        {
            if (positions.containsKey(atom))
            {
                shared++;
            }
        }
        return shared;
    }

    private void placeFirst(int ring)
    {
        placePolygon(ring, Point.ORIGIN, 0);
    }

    /** Draws a ring as a regular polygon, where {@code start} is the direction from its middle to its first atom. */
    private void placePolygon(int ring, Point centre, double start)
    {
        List<Atom> atoms = rings.get(ring);
        int size = atoms.size();
        double radius = 1 / (2 * Math.sin(Math.PI / size));
        for (int atom = 0; atom < size; atom++)
        {
            positions.put(atoms.get(atom), centre.plus(Point.polar(start + atom * AngleFan.TURN / size, radius)));
        }
        centres[ring] = centre;
    }

    /** Draws a ring that shares at least one atom with what is already drawn. */
    private void placeAttached(int ring)
    {
        List<Atom> atoms = rings.get(ring);
        int size = atoms.size();
        boolean[] fixed = new boolean[size];
        int count = 0;
        for (int atom = 0; atom < size; atom++)
        {
            fixed[atom] = positions.containsKey(atoms.get(atom));
            if (fixed[atom])
            {
                count++;
            }
        }

        if (count == 1)
        {
            placeSpiro(ring, fixed);
            return;
        }

        for (int from = 0; from < size; from++)
        {
            if (!fixed[from] || fixed[(from + 1) % size])
            {
                continue;
            }
            // from is the last drawn atom before a run of undrawn ones ending at the next drawn atom
            int to = (from + 1) % size;
            int missing = 0;
            while (!fixed[to])
            {
                to = (to + 1) % size;
                missing++;
            }
            placeArc(ring, from, to, missing);
        }
        centres[ring] = centroid(atoms);
    }

    /** Draws a ring touching what is drawn at the single {@code fixed} atom, as a polygon pointing away from it. */
    private void placeSpiro(int ring, boolean[] fixed)
    {
        List<Atom> atoms = rings.get(ring);
        int size = atoms.size();
        int anchor = 0;
        while (!fixed[anchor])
        {
            anchor++;
        }
        Point joint = positions.get(atoms.get(anchor));

        // point into the roomiest gap among the bonds already leaving the joint, however many rings meet there
        List<Double> taken = new ArrayList<>();
        for (List<Atom> other : rings)
        {
            int at = indexIn(other, atoms.get(anchor));
            if (at < 0)
            {
                continue;
            }
            for (int offset : new int[] {-1, 1})
            {
                Point neighbour = positions.get(other.get(Math.floorMod(at + offset, other.size())));
                if (neighbour != null)
                {
                    taken.add(neighbour.minus(joint).angle());
                }
            }
        }
        double away = taken.isEmpty() ? 0 : AngleFan.fillGaps(taken, 1).getFirst();
        double radius = 1 / (2 * Math.sin(Math.PI / size));
        Point centre = joint.plus(Point.polar(away, radius));
        double start = away + Math.PI - anchor * AngleFan.TURN / size;
        placePolygon(ring, centre, start);
    }

    /** Where the very atom sits in the ring, or {@code -1} if it is not in it. */
    private static int indexIn(List<Atom> ring, Atom atom)
    {
        for (int index = 0; index < ring.size(); index++)
        {
            if (ring.get(index) == atom)
            {
                return index;
            }
        }
        return -1;
    }

    /**
     * Draws the {@code missing} undrawn atoms between two drawn ones on an arc bulging away from what is drawn.
     *
     * @param from the ring position of the drawn atom the run starts after
     * @param to the ring position of the drawn atom the run ends before
     */
    private void placeArc(int ring, int from, int to, int missing)
    {
        List<Atom> atoms = rings.get(ring);
        Point start = positions.get(atoms.get(from));
        Point end = positions.get(atoms.get(to));
        Point chord = end.minus(start);
        double length = chord.length();
        Point middle = start.plus(chord.scale(0.5));
        Point normal = new Point(-chord.y(), chord.x()).scale(1 / length);

        Point reference = referenceFor(middle, atoms.get(from), atoms.get(to), ring);
        Point bulge = normal.scale(Math.signum(normal.x() * (middle.x() - reference.x()) + normal.y() * (middle.y() - reference.y())));
        if (bulge.length() < EPSILON)
        {
            bulge = normal;
        }

        int segments = missing + 1;
        if (length >= segments - EPSILON)
        {
            // already as stretched as the bonds allow, so the run is straight
            for (int step = 1; step <= missing; step++)
            {
                positions.put(atoms.get((from + step) % atoms.size()), start.plus(chord.scale((double) step / segments)));
            }
            return;
        }

        double step = angleFor(segments, length);
        double radius = 1 / (2 * Math.sin(step / 2));
        double half = segments * step / 2;
        Point centre = middle.minus(bulge.scale(radius * Math.cos(half)));
        double first = start.minus(centre).angle();
        double sweep = 2 * half;
        double delta = AngleFan.normalise(end.minus(centre).angle() - first);
        double direction;
        if (Math.abs(sweep - Math.PI) < EPSILON)
        {
            // a semicircle reaches the far end either way round, so the side it bulges to decides
            Point arcMiddle = centre.plus(Point.polar(first + half, radius));
            direction = arcMiddle.minus(middle).x() * bulge.x() + arcMiddle.minus(middle).y() * bulge.y() >= 0 ? 1 : -1;
        }
        else
        {
            // the far end lies a whole sweep on from the start, whichever way round that is
            direction = Math.abs(delta - sweep) <= Math.abs(delta - (AngleFan.TURN - sweep)) ? 1 : -1;
        }

        for (int index = 1; index <= missing; index++)
        {
            positions.put(atoms.get((from + index) % atoms.size()), centre.plus(Point.polar(first + direction * index * step, radius)));
        }
    }

    /**
     * The angle each unit chord of an arc subtends at its centre, where {@code segments} of them span {@code span}.
     *
     * @param span the distance between the arc's ends, which is less than {@code segments}
     */
    private static double angleFor(int segments, double span)
    {
        // sin(segments * t / 2) / sin(t / 2) falls steadily from segments to nothing over this range
        double low = 0;
        double high = AngleFan.TURN / segments;
        for (int round = 0; round < BISECTIONS; round++)
        {
            double middle = (low + high) / 2;
            double reach = Math.sin(segments * middle / 2) / Math.sin(middle / 2);
            if (reach > span)
            {
                low = middle;
            }
            else
            {
                high = middle;
            }
        }
        return (low + high) / 2;
    }

    /**
     * The point on the side of an attachment that a new ring should bulge away from.
     *
     * @param near the point being built out from
     * @param second the attachment's other end, or {@code null} if it is a single atom
     * @param except the ring being drawn, which is no reference for itself
     */
    private Point referenceFor(Point near, Atom first, Atom second, int except)
    {
        for (int ring = 0; ring < rings.size(); ring++)
        {
            if (ring != except && centres[ring] != null && holds(ring, first) && (second == null || holds(ring, second)))
            {
                return centres[ring];
            }
        }
        // walk the rings in order, as an identity map iterates in a different order each run
        List<Atom> placed = new ArrayList<>();
        Map<Atom, Boolean> seen = new IdentityHashMap<>();
        for (List<Atom> ring : rings)
        {
            for (Atom atom : ring)
            {
                if (positions.containsKey(atom) && seen.put(atom, true) == null)
                {
                    placed.add(atom);
                }
            }
        }
        return centroid(placed);
    }

    /** Whether the ring contains that very atom, as atoms are only equal to themselves here. */
    private boolean holds(int ring, Atom atom)
    {
        for (Atom member : rings.get(ring))
        {
            if (member == atom)
            {
                return true;
            }
        }
        return false;
    }

    /** The middle of the drawn atoms. */
    private Point centroid(Iterable<Atom> atoms)
    {
        double x = 0;
        double y = 0;
        int count = 0;
        for (Atom atom : atoms)
        {
            Point position = positions.get(atom);
            if (position != null)
            {
                x += position.x();
                y += position.y();
                count++;
            }
        }
        return new Point(x / count, y / count);
    }
}
