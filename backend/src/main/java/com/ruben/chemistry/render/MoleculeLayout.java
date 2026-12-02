package com.ruben.chemistry.render;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.core.Chirality;
import com.ruben.chemistry.core.DoubleBondStereo;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.core.RingAnalysis;
import com.ruben.chemistry.core.StereoDeclaration;
import com.ruben.chemistry.render.rings.LayoutQuality;
import com.ruben.chemistry.render.rings.RingDrawer;
import com.ruben.chemistry.render.rings.RingEffort;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/** Lays a {@link Molecule} out into a {@link Structure2D}. */
public final class MoleculeLayout
{
    /** The direction of the first neighbour of a straight-chain layout's starting atom. */
    private static final double STRAIGHT_START = 0;

    /** How far a chain turns at an atom it passes straight through. */
    private static final double STRAIGHT_TURN = Math.PI;

    /** The direction of the first neighbour of a zig-zag layout's starting atom. */
    private static final double ZIGZAG_START = -Math.PI / 6;

    /** How far a zig-zag chain turns at each atom. */
    private static final double ZIGZAG_TURN = 2 * Math.PI / 3;

    /** The most neighbours an atom can have and still be drawn trigonal about a double bond. */
    private static final int TRIGONAL_NEIGHBOURS = 3;

    /** The distance in bond lengths below which two atoms collide. */
    private static final double COLLISION_DISTANCE = 0.5;

    /** How many directions a fan is tried in when spinning it clear of collisions. */
    private static final int COLLISION_ROTATIONS = 24;

    /** The penalty, in bond lengths of clearance, for a substituent bond crossing a bond or lying across a ring. */
    private static final double CROSSING_PENALTY = 10;

    /** How many passes are made over a part to swing branches clear of collisions. */
    private static final int REPAIR_ROUNDS = 8;

    /** The smallest angle in radians a swung branch may make with another bond of its atom. */
    private static final double MIN_BRANCH_ANGLE = Math.PI / 4.5;

    /** The offset from a bond below which a substituent counts as on the bond. */
    private static final double COLLINEAR = 1e-9;

    /** The distance in bond lengths at which a ring atom's gap is probed to tell whether it faces into a ring. */
    private static final double RING_PROBE = 0.1;

    /** The position of a ligand the options leave off the page. */
    private static final int UNDRAWN = -1;

    private final Molecule molecule;
    private final MoleculeSnapshot snapshot;
    private final DepictionOptions options;
    private final RingDrawer ringDrawer;
    private final List<Atom> atoms;
    private final Map<Atom, Integer> indices;

    /** Each molecule bond's index in {@link Molecule#bonds()}. */
    private final Map<Bond, Integer> bondIndices = new IdentityHashMap<>();

    /** Where each atom ended up, by atom index. */
    private final Point[] positions;

    /** Each atom's placement index, by atom index. */
    private final int[] placementOfAtom;

    /** The placements of the hydrogens made up for each atom, by atom index. */
    private final List<List<Integer>> hydrogensOfAtom;

    /** Which atoms have been placed, by atom index. */
    private final boolean[] placed;

    private final List<AtomPlacement> placements = new ArrayList<>();
    private final List<BondPlacement> bonds = new ArrayList<>();

    private final List<RingPlacement> ringPlacements = new ArrayList<>();

    /** Every ring as its atoms in order around it, or {@code null} until needed. */
    private List<List<Atom>> ringOrders;

    /** Where each bond sits in {@link #bonds}, by the placement pair it joins. */
    private final Map<Long, Integer> bondsByPair = new HashMap<>();

    /** Every declared double bond configuration, by the atom pair it spans. */
    private final Map<Long, StereoDeclaration.DoubleBond> configurations = new HashMap<>();

    /** Per disconnected part, its half-open placement range then its fragment index. */
    private final List<int[]> parts = new ArrayList<>();

    /** Where the part being laid out starts in {@link #placements}. */
    private int partStart;

    private MoleculeLayout(Molecule molecule, DepictionOptions options, RingDrawer ringDrawer)
    {
        this.molecule = molecule;
        this.snapshot = MoleculeSnapshot.of(molecule);
        this.options = options;
        this.ringDrawer = ringDrawer;
        this.atoms = molecule.atoms();
        this.indices = new IdentityHashMap<>();
        this.positions = new Point[atoms.size()];
        this.placementOfAtom = new int[atoms.size()];
        this.hydrogensOfAtom = new ArrayList<>(atoms.size());
        this.placed = new boolean[atoms.size()];
        for (int index = 0; index < atoms.size(); index++)
        {
            indices.put(atoms.get(index), index);
            hydrogensOfAtom.add(new ArrayList<>());
        }
        List<Bond> moleculeBonds = molecule.bonds();
        for (int index = 0; index < moleculeBonds.size(); index++)
        {
            bondIndices.put(moleculeBonds.get(index), index);
        }
    }

    /** Lays a molecule out as an ordinary structural diagram. */
    public static Structure2D layout(Molecule molecule)
    {
        return layout(molecule, DepictionOptions.defaults());
    }

    /**
     * Lays a molecule out.
     *
     * @throws IllegalArgumentException if {@code molecule} declares a parity at an atom whose hydrogen the options leave undrawn
     */
    public static Structure2D layout(Molecule molecule, DepictionOptions options)
    {
        return layOut(molecule, options, new RingDrawer(ringEffort(options, options.ringRanking() + 1)));
    }

    /**
     * Lays a molecule out several ways, ignoring the options' ring ranking.
     *
     * @param alternatives how many layouts to look for, at least 1
     * @return the distinct layouts, best first
     * @throws IllegalArgumentException if {@code alternatives} is less than 1 or a parity is declared at an atom whose hydrogen the options leave undrawn
     */
    public static List<Structure2D> layouts(Molecule molecule, DepictionOptions options, int alternatives)
    {
        if (alternatives < 1)
        {
            throw new IllegalArgumentException("At least one layout is wanted, but was " + alternatives);
        }
        RingDrawer ringDrawer = new RingDrawer(ringEffort(options, alternatives));
        List<Structure2D> layouts = new ArrayList<>();
        for (int ranking = 0; ranking < alternatives; ranking++)
        {
            Structure2D layout = layOut(molecule, options.withRingRanking(ranking), ringDrawer);
            if (layouts.stream().noneMatch(kept -> kept.depiction().looksLike(layout.depiction())))
            {
                layouts.add(layout);
            }
        }
        return layouts;
    }

    private static RingEffort ringEffort(DepictionOptions options, int wanted)
    {
        return new RingEffort(options.projectCages(), options.ringRefinement(), wanted);
    }

    private static Structure2D layOut(Molecule molecule, DepictionOptions options, RingDrawer ringDrawer)
    {
        MoleculeLayout layout = new MoleculeLayout(molecule, options, ringDrawer);
        return new Structure2D(layout.build(), layout.snapshot);
    }

    private Depiction build()
    {
        if (atoms.isEmpty())
        {
            return Depiction.empty();
        }
        readConfigurations();

        for (Atom atom : atoms)
        {
            if (!placed[indexOf(atom)])
            {
                layOutPart(atom);
            }
        }

        applyParities();
        markVertices();
        for (int[] part : parts)
        {
            for (int placement = part[0]; placement < part[1]; placement++)
            {
                placements.set(placement, placements.get(placement).inFragment(part[2]));
            }
        }
        return new Depiction(placements, bonds, ringPlacements, centreParts());
    }

    /** Marks every plain carbon as a bare corner in a skeletal drawing, unless it is lone. */
    private void markVertices()
    {
        if (options.style() != DepictionStyle.SKELETAL)
        {
            return;
        }

        int[] degrees = degreesOfPlacements();
        for (int index = 0; index < placements.size(); index++)
        {
            AtomPlacement placement = placements.get(index);
            boolean plainCarbon = placement.element().equals("C")
                && placement.charge() == 0
                && placement.isotope().isEmpty();
            placements.set(index, placement.asVertex(plainCarbon && degrees[index] > 0));
        }
    }

    /** Collects the declared double bond configurations. */
    private void readConfigurations()
    {
        for (StereoDeclaration declaration : molecule.stereochemistry().declarations())
        {
            if (declaration instanceof StereoDeclaration.DoubleBond configuration)
            {
                long pair = StereoDeclaration.DoubleBond.pairKey(configuration.firstAtom(), configuration.secondAtom());
                configurations.put(pair, configuration);
            }
        }
    }

    /** Places every atom of the connected part containing {@code root}, which goes at the origin. */
    private void layOutPart(Atom root)
    {
        int start = placements.size();
        partStart = start;
        Deque<Walk> pending = new ArrayDeque<>();
        if (isRingAtom(root))
        {
            placeRingSystem(root, Point.ORIGIN, Double.NaN, pending);
        }
        else
        {
            place(root, Point.ORIGIN);
            pending.push(new Walk(root, null, null, Double.NaN, 1));
        }
        while (!pending.isEmpty())
        {
            expand(pending.pop(), pending);
        }
        if (options.ringRefinement().isEnabled())
        {
            repairBranches();
        }

        parts.add(new int[] {start, placements.size(), snapshot.getFragmentIndexOf(indexOf(root))});
    }

    private boolean isRingAtom(Atom atom)
    {
        return molecule.ringCount(atom) > 0;
    }

    /**
     * Places the ring system containing {@code entry}, adding its atoms to the pending walk.
     *
     * @param backAngle direction of the atom the walk came from, {@link Double#NaN} if none
     * @return {@code entry}'s placement index
     */
    private int placeRingSystem(Atom entry, Point position, double backAngle, Deque<Walk> pending)
    {
        // the system is every atom reachable along ring bonds
        List<Atom> system = new ArrayList<>();
        Map<Atom, Boolean> seen = new IdentityHashMap<>();
        Deque<Atom> queue = new ArrayDeque<>();
        queue.add(entry);
        seen.put(entry, true);
        while (!queue.isEmpty())
        {
            Atom atom = queue.poll();
            system.add(atom);
            for (Bond bond : molecule.bondsOf(atom))
            {
                Atom other = bond.getOther(atom);
                if (molecule.ringBonds().contains(bond) && seen.put(other, true) == null)
                {
                    queue.add(other);
                }
            }
        }

        List<List<Atom>> systemRings = new ArrayList<>();
        for (List<Atom> ring : ringsOfMolecule())
        {
            if (seen.containsKey(ring.getFirst()))
            {
                systemRings.add(ring);
            }
        }

        List<Map<Atom, Point>> drawings = ringDrawer.draw(systemRings);
        // pick the ring layout by the requested ranking
        Map<Atom, Point> local = drawings.get(Math.min(options.ringRanking(), drawings.size() - 1));
        Point origin = local.get(entry);

        // turn the system so the entry atom's way out points at the atom the walk came from
        double turn = 0;
        if (!Double.isNaN(backAngle))
        {
            Point inwards = Point.ORIGIN;
            for (Bond bond : molecule.bondsOf(entry))
            {
                Point neighbour = local.get(bond.getOther(entry));
                if (neighbour != null && molecule.ringBonds().contains(bond))
                {
                    Point towards = neighbour.minus(origin);
                    inwards = inwards.plus(towards.scale(1 / towards.length()));
                }
            }
            turn = backAngle - (inwards.length() > 1e-9 ? inwards.scale(-1).angle() : 0);
        }

        for (Atom atom : system)
        {
            Point offset = local.get(atom).minus(origin);
            Point at = position.plus(Point.polar(offset.angle() + turn, offset.length()));
            place(atom, at);
        }

        for (Bond bond : molecule.bonds())
        {
            if (molecule.ringBonds().contains(bond) && seen.containsKey(bond.first()))
            {
                addBond(placementOfAtom[indexOf(bond.first())], placementOfAtom[indexOf(bond.second())], bond);
            }
        }

        for (List<Atom> ring : systemRings)
        {
            List<Integer> members = new ArrayList<>();
            for (Atom atom : ring)
            {
                members.add(placementOfAtom[indexOf(atom)]);
            }
            // only an aromatic-notation ring needs a circle, as a Kekulé ring draws its double bonds
            RingAnalysis analysis = RingAnalysis.of(molecule, ring);
            boolean aromatic = analysis.notation() == RingAnalysis.Notation.AROMATIC && analysis.isAromatic();
            ringPlacements.add(new RingPlacement(members, aromatic && options.style() == DepictionStyle.SKELETAL));
        }

        for (Atom atom : system)
        {
            pending.push(new Walk(atom, null, null, Double.NaN, 1));
        }
        return placementOfAtom[indexOf(entry)];
    }

    /** Every ring as its atoms in order around it. */
    private List<List<Atom>> ringsOfMolecule()
    {
        if (ringOrders == null)
        {
            ringOrders = new ArrayList<>();
            for (Molecule ring : molecule.rings())
            {
                List<Atom> order = new ArrayList<>();
                Atom first = ring.atoms().getFirst();
                Atom previous = null;
                Atom current = first;
                do
                {
                    order.add(current);
                    Atom next = null;
                    for (Bond bond : ring.bondsOf(current))
                    {
                        Atom other = bond.getOther(current);
                        if (other != previous)
                        {
                            next = other;
                            break;
                        }
                    }
                    previous = current;
                    current = next;
                }
                while (current != first && current != null);
                ringOrders.add(canonical(order));
            }
            // sort the rings so a molecule is always drawn the same way
            ringOrders.sort(Comparator.comparing(
                    (List<Atom> ring) -> ring.stream().map(this::indexOf).toList(),
                    (first, second) ->
                    {
                        for (int at = 0; at < Math.min(first.size(), second.size()); at++)
                        {
                            int compared = Integer.compare(first.get(at), second.get(at));
                            if (compared != 0)
                            {
                                return compared;
                            }
                        }
                        return Integer.compare(first.size(), second.size());
                    }));
        }
        return ringOrders;
    }

    /** The ring starting at its lowest-numbered atom and heading for its lower-numbered neighbour. */
    private List<Atom> canonical(List<Atom> ring)
    {
        int size = ring.size();
        int start = 0;
        for (int at = 1; at < size; at++)
        {
            if (indexOf(ring.get(at)) < indexOf(ring.get(start)))
            {
                start = at;
            }
        }
        boolean backwards = size > 2 && indexOf(ring.get(Math.floorMod(start - 1, size))) < indexOf(ring.get((start + 1) % size));
        List<Atom> ordered = new ArrayList<>();
        for (int step = 0; step < size; step++)
        {
            ordered.add(ring.get(Math.floorMod(backwards ? start - step : start + step, size)));
        }
        return ordered;
    }

    /** Places everything hanging off a placed atom and queues its neighbours to be expanded. */
    private void expand(Walk walk, Deque<Walk> pending)
    {
        Atom atom = walk.atom();
        int index = indexOf(atom);
        Point centre = positions[index];

        List<Bond> children = childBondsOf(atom, walk.parent());
        int hydrogens = options.effectiveHydrogens().isSeparate() ? molecule.totalHydrogenCount(atom) : 0;
        int slots = children.size() + hydrogens;
        if (slots == 0)
        {
            return;
        }

        double[] directions;
        boolean ring = isRingAtom(atom);
        if (ring)
        {
            directions = ringDirections(atom, centre, slots);
            directions = avoidCollisions(walk, centre, directions, children, true);
        }
        else
        {
            directions = directionsFor(walk, slots, children);
            directions = honourConfiguration(walk, directions, children, hydrogens);
            directions = avoidCollisions(walk, centre, directions, children, false);
        }

        for (int child = 0; child < children.size(); child++)
        {
            Bond bond = children.get(child);
            Atom neighbour = bond.getOther(atom);
            Point position = centre.plus(Point.polar(directions[child], Depiction.BOND_LENGTH));
            if (isRingAtom(neighbour))
            {
                int placement = placeRingSystem(neighbour, position, directions[child] + Math.PI, pending);
                addBond(placementOfAtom[index], placement, bond);
                continue;
            }
            int placement = place(neighbour, position);
            addBond(placementOfAtom[index], placement, bond);
            pending.push(new Walk(neighbour, atom, bond, directions[child] + Math.PI, -walk.zigzagSign()));
        }

        placeHydrogens(atom, index, centre, directions, children.size());
    }

    /** Shares the substituent directions of a ring atom out over the room its ring bonds leave. */
    private double[] ringDirections(Atom atom, Point centre, int slots)
    {
        List<Double> fixed = new ArrayList<>();
        for (Bond bond : molecule.bondsOf(atom))
        {
            Atom other = bond.getOther(atom);
            if (placed[indexOf(other)])
            {
                fixed.add(positions[indexOf(other)].minus(centre).angle());
            }
        }
        if (fixed.isEmpty())
        {
            return AngleFan.evenlyAround(0, slots);
        }

        // only gaps facing away from the rings are open to substituents
        double[] edges = fixed.stream().mapToDouble(AngleFan::normalise).sorted().toArray();
        List<double[]> open = new ArrayList<>();
        for (int edge = 0; edge < edges.length; edge++)
        {
            double end = edge + 1 < edges.length ? edges[edge + 1] : edges[0] + AngleFan.TURN;
            double span = end - edges[edge];
            Point probe = centre.plus(Point.polar(edges[edge] + span / 2, RING_PROBE));
            if (!insideRingOf(atom, probe))
            {
                open.add(new double[] {edges[edge], span});
            }
        }
        if (open.isEmpty())
        {
            return AngleFan.fillGaps(fixed, slots).stream().mapToDouble(Double::doubleValue).toArray();
        }

        // each substituent goes to the gap left roomiest
        int[] taken = new int[open.size()];
        int[] chosen = new int[slots];
        for (int slot = 0; slot < slots; slot++)
        {
            int roomiest = 0;
            for (int gap = 1; gap < open.size(); gap++)
            {
                if (open.get(gap)[1] / (taken[gap] + 2) > open.get(roomiest)[1] / (taken[roomiest] + 2) + COLLINEAR)
                {
                    roomiest = gap;
                }
            }
            taken[roomiest]++;
            chosen[slot] = roomiest;
        }

        int[] used = new int[open.size()];
        double[] directions = new double[slots];
        for (int slot = 0; slot < slots; slot++)
        {
            int gap = chosen[slot];
            used[gap]++;
            directions[slot] = open.get(gap)[0] + open.get(gap)[1] * used[gap] / (taken[gap] + 1.0);
        }
        return directions;
    }

    /** Whether a point lies inside any ring the atom is in. */
    private boolean insideRingOf(Atom atom, Point point)
    {
        int placement = placementOfAtom[indexOf(atom)];
        for (RingPlacement ring : ringPlacements)
        {
            if (!ring.atoms().contains(placement))
            {
                continue;
            }
            boolean inside = false;
            List<Integer> members = ring.atoms();
            for (int member = 0, previous = members.size() - 1; member < members.size(); previous = member++)
            {
                Point a = placements.get(members.get(member)).position();
                Point b = placements.get(members.get(previous)).position();
                if ((a.y() > point.y()) != (b.y() > point.y())
                    && point.x() < (b.x() - a.x()) * (point.y() - a.y()) / (b.y() - a.y()) + a.x())
                {
                    inside = !inside;
                }
            }
            if (inside)
            {
                return true;
            }
        }
        return false;
    }

    /** The bonds leading to atoms still to be placed. */
    private List<Bond> childBondsOf(Atom atom, Atom parent)
    {
        List<Bond> children = new ArrayList<>();
        for (Bond bond : molecule.bondsOf(atom))
        {
            Atom other = bond.getOther(atom);
            if (other != parent && !placed[indexOf(other)])
            {
                children.add(bond);
            }
        }
        return children;
    }

    /**
     * Shares out the directions an atom's neighbours sit in.
     *
     * @param children bonds to the neighbours still to be placed, the first being where the chain carries on
     */
    private double[] directionsFor(Walk walk, int slots, List<Bond> children)
    {
        if (walk.parent() == null)
        {
            double start = options.chainGeometry() == ChainGeometry.ZIGZAG ? ZIGZAG_START : STRAIGHT_START;
            return AngleFan.evenlyAround(start, slots);
        }

        double back = walk.backAngle();
        List<Double> fixed = new ArrayList<>();
        fixed.add(back);

        double[] directions = new double[slots];
        int next = 0;
        if (!children.isEmpty())
        {
            double onwards = back + continuationTurn(walk, children.getFirst().order(), slots + 1);
            fixed.add(onwards);
            directions[next++] = onwards;
        }

        for (double direction : AngleFan.fillGaps(fixed, slots - next))
        {
            directions[next++] = direction;
        }
        return directions;
    }

    /** The turn from the incoming bond to the outgoing bond. */
    private double continuationTurn(Walk walk, BondOrder onwards, int neighbours)
    {
        BondOrder arrived = walk.parentBond().order();

        // triple bonds or two consecutive trigonal bonds continue straight
        if (arrived == BondOrder.TRIPLE || onwards == BondOrder.TRIPLE || (isTrigonal(arrived) && isTrigonal(onwards)))
        {
            return STRAIGHT_TURN;
        }

        // three neighbours, or fewer with a trigonal bond, zigzag
        if (neighbours == TRIGONAL_NEIGHBOURS
                || (neighbours < TRIGONAL_NEIGHBOURS && (isTrigonal(arrived) || isTrigonal(onwards))))
        {
            return walk.zigzagSign() * ZIGZAG_TURN;
        }

        // otherwise follow the configured chain geometry
        if (options.chainGeometry() == ChainGeometry.ZIGZAG)
        {
            return walk.zigzagSign() * ZIGZAG_TURN;
        }
        return STRAIGHT_TURN;
    }

    /** Whether a bond of this order leaves its atoms trigonal. */
    private static boolean isTrigonal(BondOrder order)
    {
        return order == BondOrder.DOUBLE || order == BondOrder.AROMATIC;
    }

    /**
     * Moves an atom's free neighbours if they would collide with what is already placed.
     * <p>
     * Alternatives are scored like the first choice and never break a declared double bond configuration.
     *
     * @param ring whether the atom is on a ring, so its neighbours choose among the gaps between its ring bonds
     */
    private double[] avoidCollisions(Walk walk, Point centre, double[] directions, List<Bond> children, boolean ring)
    {
        int free = firstFreeSlot(walk, children);
        if (free >= directions.length)
        {
            return directions;
        }

        double[] radii = new double[directions.length];
        for (int slot = 0; slot < radii.length; slot++)
        {
            radii[slot] = slot < children.size() ? Depiction.BOND_LENGTH : Depiction.HYDROGEN_BOND_LENGTH;
        }

        List<Point> occupied = occupiedAround(centre, directions, radii, free);
        List<Point[]> drawn = segmentsAround(centre, directions, radii, free);
        double best = quality(walk.atom(), centre, directions, radii, free, occupied, drawn, ring);
        if (best >= COLLISION_DISTANCE)
        {
            return directions;
        }

        int hydrogens = directions.length - children.size();
        double[] chosen = directions;
        List<double[]> alternatives = ring
            ? gapsFor(centre, walk.atom(), directions.length)
            : spinsOf(directions, free);
        for (double[] candidate : alternatives)
        {
            if (!configurationHolds(walk, candidate, children, hydrogens))
            {
                continue;
            }
            double gained = quality(walk.atom(), centre, candidate, radii, free, occupied, drawn, ring);
            if (gained > best + COLLINEAR)
            {
                best = gained;
                chosen = candidate;
            }
        }
        return chosen;
    }

    /** The directions with the free ones turned together by each {@link #COLLISION_ROTATIONS} step, smallest turns first. */
    private static List<double[]> spinsOf(double[] directions, int free)
    {
        List<double[]> spins = new ArrayList<>();
        for (int step = 1; step <= COLLISION_ROTATIONS / 2; step++)
        {
            for (int sign = 1; sign >= -1; sign -= 2)
            {
                double offset = sign * step * 2 * Math.PI / COLLISION_ROTATIONS;
                double[] spun = directions.clone();
                for (int slot = free; slot < spun.length; slot++)
                {
                    spun[slot] = AngleFan.normalise(spun[slot] + offset);
                }
                spins.add(spun);
            }
        }
        return spins;
    }

    /** Each way of putting all neighbours evenly into one gap between the ring atom's placed bonds. */
    private List<double[]> gapsFor(Point centre, Atom atom, int slots)
    {
        List<Double> fixed = new ArrayList<>();
        for (Bond bond : molecule.bondsOf(atom))
        {
            Atom other = bond.getOther(atom);
            if (placed[indexOf(other)])
            {
                fixed.add(positions[indexOf(other)].minus(centre).angle());
            }
        }
        List<double[]> gaps = new ArrayList<>();
        if (fixed.size() < 2)
        {
            return gaps;
        }
        double[] edges = fixed.stream().mapToDouble(AngleFan::normalise).sorted().toArray();
        for (int edge = 0; edge < edges.length; edge++)
        {
            double end = edge + 1 < edges.length ? edges[edge + 1] : edges[0] + AngleFan.TURN;
            double[] directions = new double[slots];
            for (int slot = 0; slot < slots; slot++)
            {
                directions[slot] = AngleFan.normalise(edges[edge] + (end - edges[edge]) * (slot + 1) / (slots + 1.0));
            }
            gaps.add(directions);
        }
        return gaps;
    }

    /**
     * Scores a fan of neighbours, higher being better.
     * <p>
     * It is the clearance from what is drawn, less {@link #CROSSING_PENALTY} per bond that crosses another or runs through a ring.
     *
     * @param radii distance of each neighbour along its direction
     * @param free the first direction that can still move
     * @param occupied the atoms already drawn
     * @param drawn the bonds already drawn
     */
    private double quality(
        Atom atom,
        Point centre,
        double[] directions,
        double[] radii,
        int free,
        List<Point> occupied,
        List<Point[]> drawn,
        boolean ring)
    {
        double quality = clearance(centre, directions, radii, free, occupied, drawn, 0);
        for (int slot = free; slot < directions.length; slot++)
        {
            Point point = centre.plus(Point.polar(directions[slot], radii[slot]));
            for (Point[] bond : drawn)
            {
                boolean touching = bond[0].distanceTo(centre) <= COLLINEAR || bond[1].distanceTo(centre) <= COLLINEAR;
                if (!touching && LayoutQuality.segmentsCross(centre, point, bond[0], bond[1]))
                {
                    quality -= CROSSING_PENALTY;
                }
            }
            if (ring && insideRingOf(atom, centre.plus(Point.polar(directions[slot], 3 * RING_PROBE))))
            {
                quality -= CROSSING_PENALTY;
            }
        }
        return quality;
    }

    /** The first slot whose direction was shared out rather than fixed. */
    private static int firstFreeSlot(Walk walk, List<Bond> children)
    {
        return walk.parent() != null && !children.isEmpty() ? 1 : 0;
    }

    /** Every atom of this part already drawn, including fixed neighbours but not the atom being expanded. */
    private List<Point> occupiedAround(Point centre, double[] directions, double[] radii, int free)
    {
        List<Point> occupied = new ArrayList<>();
        for (int placement = partStart; placement < placements.size(); placement++)
        {
            Point position = placements.get(placement).position();
            if (position.distanceTo(centre) > COLLINEAR)
            {
                occupied.add(position);
            }
        }
        for (int slot = 0; slot < free; slot++)
        {
            occupied.add(centre.plus(Point.polar(directions[slot], radii[slot])));
        }
        return occupied;
    }

    /** Every bond of this part already drawn, including those to fixed neighbours. */
    private List<Point[]> segmentsAround(Point centre, double[] directions, double[] radii, int free)
    {
        List<Point[]> drawn = new ArrayList<>();
        for (BondPlacement bond : bonds)
        {
            if (bond.first() >= partStart)
            {
                drawn.add(new Point[] {placements.get(bond.first()).position(), placements.get(bond.second()).position()});
            }
        }
        for (int slot = 0; slot < free; slot++)
        {
            drawn.add(new Point[] {centre, centre.plus(Point.polar(directions[slot], radii[slot]))});
        }
        return drawn;
    }

    /**
     * Measures the least clearance of a fan of neighbours, and their bonds, from the atoms and bonds already drawn.
     *
     * @param offset rotation applied to the free directions
     */
    private static double clearance(
        Point centre,
        double[] directions,
        double[] radii,
        int free,
        List<Point> occupied,
        List<Point[]> drawn,
        double offset)
    {
        double closest = Double.MAX_VALUE;
        for (int slot = free; slot < directions.length; slot++)
        {
            Point point = centre.plus(Point.polar(directions[slot] + offset, radii[slot]));
            for (Point taken : occupied)
            {
                // keep the neighbour clear of atoms
                closest = Math.min(closest, point.distanceTo(taken));

                // keep its bond clear of atoms
                closest = Math.min(closest, distanceToSegment(taken, centre, point));
            }
            for (Point[] bond : drawn)
            {
                // keep the neighbour clear of bonds
                closest = Math.min(closest, distanceToSegment(point, bond[0], bond[1]));
            }
        }
        return closest;
    }

    /** The distance from a point to the nearest point of a line segment. */
    private static double distanceToSegment(Point point, Point from, Point to)
    {
        Point along = to.minus(from);
        double length = along.x() * along.x() + along.y() * along.y();
        if (length <= COLLINEAR)
        {
            return point.distanceTo(from);
        }

        Point offset = point.minus(from);
        double fraction = (offset.x() * along.x() + offset.y() * along.y()) / length;
        double clamped = Math.clamp(fraction, 0, 1);
        return point.distanceTo(from.plus(along.scale(clamped)));
    }

    /** Mirrors the free neighbours of an atom across the incoming bond when a declared double bond configuration needs it. */
    private double[] honourConfiguration(Walk walk, double[] directions, List<Bond> children, int hydrogens)
    {
        if (configurationHolds(walk, directions, children, hydrogens))
        {
            return directions;
        }

        // otherwise mirror the directions
        double mirror = positions[indexOf(walk.atom())].minus(positions[indexOf(walk.parent())]).angle();
        double[] mirrored = new double[directions.length];
        for (int slot = 0; slot < directions.length; slot++)
        {
            mirrored[slot] = AngleFan.mirror(directions[slot], mirror);
        }
        return mirrored;
    }

    /** Whether the directions draw the declared configuration of the double bond arrived along, true if there is none to show. */
    private boolean configurationHolds(Walk walk, double[] directions, List<Bond> children, int hydrogens)
    {
        Atom atom = walk.atom();
        Atom parent = walk.parent();
        if (parent == null)
        {
            return true;
        }

        int atomIndex = indexOf(atom);
        int parentIndex = indexOf(parent);
        StereoDeclaration.DoubleBond declaration = configurations.get(StereoDeclaration.DoubleBond.pairKey(parentIndex, atomIndex));
        if (declaration == null)
        {
            return true;
        }

        Point axis = positions[atomIndex].minus(positions[parentIndex]);
        Optional<Reference> near = referenceBeside(parent, atom, axis);
        Optional<Reference> far = prospectiveReferenceBeside(atom, children, hydrogens, directions, axis);
        // with nothing beside either end, the bond shows no configuration
        if (near.isEmpty() || far.isEmpty())
        {
            return true;
        }

        boolean parentIsFirst = declaration.firstAtom() == parentIndex;
        DoubleBondStereo wanted = parentIsFirst
            ? declaration.configurationAgainst(near.get().atom(), far.get().atom())
            : declaration.configurationAgainst(far.get().atom(), near.get().atom());

        boolean sameSide = near.get().side() == far.get().side();
        return sameSide == (wanted == DoubleBondStereo.SAME_SIDE);
    }

    /** Picks a substituent of a placed double bond end to measure its configuration from, or empty if nothing sits beside the bond. */
    private Optional<Reference> referenceBeside(Atom atom, Atom across, Point axis)
    {
        int index = indexOf(atom);
        Point centre = positions[index];
        for (Bond bond : molecule.bondsOf(atom))
        {
            Atom other = bond.getOther(atom);
            if (other == across)
            {
                continue;
            }
            int side = sideOf(axis, positions[indexOf(other)].minus(centre));
            if (side != 0)
            {
                return Optional.of(new Reference(indexOf(other), side));
            }
        }

        // a hydrogen is only a usable reference when there is just one, as a declaration only says "the implicit hydrogen"
        List<Integer> hydrogens = hydrogensOfAtom.get(index);
        if (hydrogens.size() == 1)
        {
            int side = sideOf(axis, placements.get(hydrogens.getFirst()).position().minus(centre));
            if (side != 0)
            {
                return Optional.of(new Reference(StereoDeclaration.IMPLICIT_HYDROGEN, side));
            }
        }
        return Optional.empty();
    }

    /** Picks a substituent of a double bond end about to be expanded, from the directions its neighbours would sit in. */
    private Optional<Reference> prospectiveReferenceBeside(Atom atom, List<Bond> children, int hydrogens, double[] directions, Point axis)
    {
        for (int child = 0; child < children.size(); child++)
        {
            int side = sideOf(axis, Point.polar(directions[child], Depiction.BOND_LENGTH));
            if (side != 0)
            {
                return Optional.of(new Reference(indexOf(children.get(child).getOther(atom)), side));
            }
        }
        if (hydrogens == 1)
        {
            int side = sideOf(axis, Point.polar(directions[children.size()], Depiction.BOND_LENGTH));
            if (side != 0)
            {
                return Optional.of(new Reference(StereoDeclaration.IMPLICIT_HYDROGEN, side));
            }
        }
        return Optional.empty();
    }

    /** Returns 1 or -1 for the side of the axis the offset is on, or 0 if it lies along the axis. */
    private static int sideOf(Point axis, Point offset)
    {
        double side = axis.cross(offset);
        if (Math.abs(side) <= COLLINEAR)
        {
            return 0;
        }
        return side > 0 ? 1 : -1;
    }

    /**
     * Places an atom's hydrogens as separate atoms, labelled by isotope where needed.
     *
     * @param from the first direction not taken by a bonded neighbour
     */
    private void placeHydrogens(Atom atom, int index, Point centre, double[] directions, int from)
    {
        if (!options.effectiveHydrogens().isSeparate())
        {
            return;
        }

        int slot = from;
        for (Map.Entry<Integer, Integer> nuclide : molecule.hydrogenIsotopeCounts(atom).entrySet())
        {
            int massNumber = nuclide.getKey();
            // unlabelled hydrogen already means protium
            OptionalInt isotope = massNumber > 1 ? OptionalInt.of(massNumber) : OptionalInt.empty();
            for (int count = 0; count < nuclide.getValue(); count++)
            {
                Point position = centre.plus(Point.polar(directions[slot++], Depiction.HYDROGEN_BOND_LENGTH));
                int placement = addPlacement("H", isotope, 0, 0, false, OptionalInt.empty(), position);
                hydrogensOfAtom.get(index).add(placement);
                addBond(placementOfAtom[index], placement, BondOrder.SINGLE);
            }
        }
    }

    /**
     * Swings or flips whole branches about the atom they hang from while that lowers the part's collision cost.
     * <p>
     * A branch is everything beyond a non-ring bond, and a move never breaks a declared double bond configuration.
     */
    private void repairBranches()
    {
        for (int round = 0; round < REPAIR_ROUNDS; round++)
        {
            boolean improved = false;
            for (Bond bond : molecule.bonds())
            {
                if (!molecule.ringBonds().contains(bond) && placedInThisPart(bond.first()) && placedInThisPart(bond.second()))
                {
                    improved |= repairBranch(bond);
                    if (collisionCost() <= 0)
                    {
                        return;
                    }
                }
            }
            if (!improved)
            {
                return;
            }
        }
    }

    private boolean placedInThisPart(Atom atom)
    {
        return placed[indexOf(atom)] && placementOfAtom[indexOf(atom)] >= partStart;
    }

    /** Tries every way of moving the smaller side of a non-ring bond and keeps the best, returning whether anything moved. */
    private boolean repairBranch(Bond bond)
    {
        List<Atom> far = sideBeyond(bond.second(), bond.first());
        List<Atom> near = sideBeyond(bond.first(), bond.second());
        Atom pivot = far.size() <= near.size() ? bond.first() : bond.second();
        Atom root = pivot == bond.first() ? bond.second() : bond.first();
        List<Atom> branch = far.size() <= near.size() ? far : near;
        if (isLinearAbout(pivot, bond))
        {
            return false;
        }

        List<Integer> moved = new ArrayList<>();
        for (Atom atom : branch)
        {
            moved.add(placementOfAtom[indexOf(atom)]);
            moved.addAll(hydrogensOfAtom.get(indexOf(atom)));
        }
        Point[] original = new Point[moved.size()];
        for (int at = 0; at < original.length; at++)
        {
            original[at] = placements.get(moved.get(at)).position();
        }

        Point about = positions[indexOf(pivot)];
        double axis = positions[indexOf(root)].minus(about).angle();
        int violations = violatedConfigurations();
        double best = collisionCost();
        if (best <= 0)
        {
            return false;
        }

        Point[] chosen = null;
        for (int move = 0; move <= COLLISION_ROTATIONS; move++)
        {
            Point[] candidate = new Point[original.length];
            boolean turned = move > 0 && move < COLLISION_ROTATIONS;
            for (int at = 0; at < candidate.length; at++)
            {
                Point offset = original[at].minus(about);
                if (move == 0)
                {
                    candidate[at] = about.plus(Point.polar(2 * axis - offset.angle(), offset.length()));
                }
                else
                {
                    int step = (move + 1) / 2;
                    int sign = move % 2 == 1 ? 1 : -1;
                    double turn = sign * step * 2 * Math.PI / COLLISION_ROTATIONS;
                    candidate[at] = turned ? about.plus(Point.polar(offset.angle() + turn, offset.length())) : original[at];
                }
            }
            if (move > 0 && !turned || (move > 0 && !branchKeepsRoom(pivot, root, moved, candidate)))
            {
                continue;
            }

            moveTo(moved, candidate);
            double cost = collisionCost();
            boolean fine = violatedConfigurations() <= violations;
            moveTo(moved, original);
            if (fine && cost < best - COLLINEAR)
            {
                best = cost;
                chosen = candidate;
            }
        }

        if (chosen == null)
        {
            return false;
        }
        moveTo(moved, chosen);
        return true;
    }

    /** Every atom reachable from {@code start} without passing {@code across}. */
    private List<Atom> sideBeyond(Atom start, Atom across)
    {
        List<Atom> side = new ArrayList<>();
        Map<Atom, Boolean> seen = new IdentityHashMap<>();
        seen.put(across, true);
        seen.put(start, true);
        Deque<Atom> queue = new ArrayDeque<>();
        queue.add(start);
        while (!queue.isEmpty())
        {
            Atom atom = queue.poll();
            side.add(atom);
            for (Bond bond : molecule.bondsOf(atom))
            {
                Atom other = bond.getOther(atom);
                if (seen.put(other, true) == null)
                {
                    queue.add(other);
                }
            }
        }
        return side;
    }

    /** Whether the pivot has to keep its bonds in a line, so cannot have a branch swung away. */
    private boolean isLinearAbout(Atom pivot, Bond bond)
    {
        int doubles = 0;
        for (Bond other : molecule.bondsOf(pivot))
        {
            if (other.order() == BondOrder.TRIPLE)
            {
                return true;
            }
            if (other.order() == BondOrder.DOUBLE)
            {
                doubles++;
            }
        }
        return doubles > 1 && bond.order() == BondOrder.DOUBLE;
    }

    /** Whether the bond to the moved branch would still keep clear of the pivot's other bonds. */
    private boolean branchKeepsRoom(Atom pivot, Atom root, List<Integer> moved, Point[] candidate)
    {
        Point about = positions[indexOf(pivot)];
        Point leaving = null;
        for (int at = 0; at < candidate.length; at++)
        {
            if (moved.get(at) == placementOfAtom[indexOf(root)])
            {
                leaving = candidate[at].minus(about);
            }
        }
        if (leaving == null)
        {
            return false;
        }

        List<Point> others = new ArrayList<>();
        for (Bond bond : molecule.bondsOf(pivot))
        {
            Atom other = bond.getOther(pivot);
            if (other != root && placedInThisPart(other))
            {
                others.add(positions[indexOf(other)].minus(about));
            }
        }
        for (int hydrogen : hydrogensOfAtom.get(indexOf(pivot)))
        {
            others.add(placements.get(hydrogen).position().minus(about));
        }
        for (Point other : others)
        {
            double angle = Math.abs(AngleFan.normalise(leaving.angle() - other.angle() + Math.PI) - Math.PI);
            if (angle < MIN_BRANCH_ANGLE)
            {
                return false;
            }
        }
        return true;
    }

    /** Moves placements to new positions, one point per placement. */
    private void moveTo(List<Integer> moved, Point[] points)
    {
        for (int at = 0; at < points.length; at++)
        {
            AtomPlacement placement = placements.get(moved.get(at));
            placements.set(moved.get(at), placement.at(points[at]));
            if (placement.sourceAtom().isPresent())
            {
                positions[placement.sourceAtom().getAsInt()] = points[at];
            }
        }
    }

    /** How many placed double bonds do not show their declared configuration. */
    private int violatedConfigurations()
    {
        int violated = 0;
        for (StereoDeclaration.DoubleBond declaration : configurations.values())
        {
            int first = declaration.firstAtom();
            int second = declaration.secondAtom();
            if (!placed[first] || !placed[second])
            {
                continue;
            }
            Point axis = positions[second].minus(positions[first]);
            Optional<Reference> near = referenceBeside(atoms.get(first), atoms.get(second), axis);
            Optional<Reference> far = referenceBeside(atoms.get(second), atoms.get(first), axis);
            if (near.isEmpty() || far.isEmpty())
            {
                continue;
            }
            boolean sameSide = near.get().side() == far.get().side();
            DoubleBondStereo wanted = declaration.configurationAgainst(near.get().atom(), far.get().atom());
            if (sameSide != (wanted == DoubleBondStereo.SAME_SIDE))
            {
                violated++;
            }
        }
        return violated;
    }

    /** How badly the part collides with itself: heavily per crossing bond pair, and by overlap per close unbonded atom pair. */
    private double collisionCost()
    {
        int size = placements.size() - partStart;
        Point[] points = new Point[size];
        for (int at = 0; at < size; at++)
        {
            points[at] = placements.get(partStart + at).position();
        }
        List<int[]> pairs = new ArrayList<>();
        boolean[][] joined = new boolean[size][size];
        for (BondPlacement bond : bonds)
        {
            if (bond.first() >= partStart)
            {
                int first = bond.first() - partStart;
                int second = bond.second() - partStart;
                pairs.add(new int[] {first, second});
                joined[first][second] = true;
                joined[second][first] = true;
            }
        }

        double cost = CROSSING_PENALTY * LayoutQuality.crossings(points, pairs.toArray(new int[0][]));
        for (int first = 0; first < size; first++)
        {
            for (int second = first + 1; second < size; second++)
            {
                double distance = points[first].distanceTo(points[second]);
                if (!joined[first][second] && distance < COLLISION_DISTANCE)
                {
                    cost += 1 + COLLISION_DISTANCE - distance;
                }
            }
        }
        return cost;
    }

    /** Gives every stereocentre a bond leaving the plane of the page. */
    private void applyParities()
    {
        int[] degrees = degreesOfPlacements();
        for (StereoDeclaration declaration : molecule.stereochemistry().declarations())
        {
            if (declaration instanceof StereoDeclaration.Tetrahedral parity)
            {
                applyParity(parity, degrees);
            }
        }
    }

    /**
     * Draws a stereocentre's parity with a wedge or hash bond.
     *
     * @throws IllegalArgumentException if a ligand is a hydrogen that cannot be made sense of
     * @throws IllegalStateException if no bond can be drawn out of the plane to show the parity
     */
    private void applyParity(StereoDeclaration.Tetrahedral declaration, int[] degrees)
    {
        int centreAtom = declaration.centre();
        int centre = placementOfAtom[centreAtom];
        Point position = placements.get(centre).position();

        int[] ligands = new int[Parity.LIGANDS];
        List<Point> ligandPositions = new ArrayList<>(Parity.LIGANDS);
        int undrawn = -1;
        for (int ligand = 0; ligand < Parity.LIGANDS; ligand++)
        {
            ligands[ligand] = placementOfLigand(centreAtom, declaration.ligands()[ligand]);
            if (ligands[ligand] == UNDRAWN)
            {
                // an undrawn hydrogen sits behind the stereocentre
                undrawn = ligand;
                ligandPositions.add(position);
            }
            else
            {
                ligandPositions.add(placements.get(ligands[ligand]).position());
            }
        }

        for (int candidate : wedgeOrder(ligands, degrees))
        {
            if (ligands[candidate] == UNDRAWN)
            {
                continue;
            }

            double[] depths = new double[Parity.LIGANDS];
            depths[candidate] = Parity.depthOf(BondStyle.WEDGE);
            if (undrawn >= 0)
            {
                // the undrawn hydrogen lies opposite the leaving bond
                depths[undrawn] = -depths[candidate];
            }

            Optional<Chirality> drawn = Parity.read(position, ligandPositions, depths);
            // a flat arrangement says nothing, so try the next
            if (drawn.isEmpty())
            {
                continue;
            }

            styleBond(centre, ligands[candidate], drawn.get() == declaration.parity() ? BondStyle.WEDGE : BondStyle.HASH);
            return;
        }

        throw new IllegalStateException("No bond at atom " + centreAtom + " can be drawn out of the plane to show its declared parity");
    }

    /**
     * The placement of a ligand given as an atom index or {@link StereoDeclaration#IMPLICIT_HYDROGEN}.
     *
     * @return the placement, or {@link #UNDRAWN} for a hydrogen the options gather into a label or leave out
     * @throws IllegalArgumentException if the ligand is a hydrogen that cannot be made sense of
     */
    private int placementOfLigand(int centreAtom, int ligand)
    {
        if (ligand != StereoDeclaration.IMPLICIT_HYDROGEN)
        {
            return placementOfAtom[ligand];
        }

        List<Integer> hydrogens = hydrogensOfAtom.get(centreAtom);
        if (hydrogens.isEmpty() && !options.effectiveHydrogens().isSeparate())
        {
            return UNDRAWN;
        }
        if (hydrogens.size() != 1)
        {
            throw new IllegalArgumentException("Atom " + centreAtom + " declares a parity about its implicit hydrogen,"
                + " which cannot be drawn: " + hydrogens.size() + " hydrogens were placed for it");
        }
        return hydrogens.getFirst();
    }

    /**
     * Orders ligands by preference for the wedge bond: hydrogen, then terminal atoms, then the rest.
     *
     * @return indices into {@code ligands}, best candidate first
     */
    private List<Integer> wedgeOrder(int[] ligands, int[] degrees)
    {
        List<Integer> order = new ArrayList<>(Parity.LIGANDS);
        for (int ligand = 0; ligand < ligands.length; ligand++)
        {
            order.add(ligand);
        }
        order.sort(Comparator.comparingInt(ligand -> rankAsWedge(ligands[ligand], degrees)));
        return order;
    }

    /** How willingly a ligand takes the bond that leaves the plane, lowest first. */
    private int rankAsWedge(int placement, int[] degrees)
    {
        if (placement == UNDRAWN)
        {
            // a ligand with no bond on the page cannot carry the leaving bond
            return Integer.MAX_VALUE;
        }
        if (placements.get(placement).isGeneratedHydrogen())
        {
            return 0;
        }
        return degrees[placement] == 1 ? 1 : 2;
    }

    /** How many bonds each placement has, by placement index. */
    private int[] degreesOfPlacements()
    {
        int[] degrees = new int[placements.size()];
        for (BondPlacement bond : bonds)
        {
            degrees[bond.first()]++;
            degrees[bond.second()]++;
        }
        return degrees;
    }

    /** Restyles the bond between two placements, drawing it from the stereocentre outwards. */
    private void styleBond(int centre, int ligand, BondStyle style)
    {
        int at = bondsByPair.get(pairOf(centre, ligand));
        BondPlacement bond = bonds.get(at);
        bonds.set(at, (bond.first() == centre ? bond : bond.reversed()).styled(style));
    }

    /** Centres each disconnected part on the origin in a frame of its own, returned in fragment order. */
    private List<FragmentFrame> centreParts()
    {
        List<FragmentFrame> frames = new ArrayList<>(parts.size());
        for (int[] part : parts)
        {
            List<Point> points = new ArrayList<>(part[1] - part[0]);
            for (int placement = part[0]; placement < part[1]; placement++)
            {
                points.add(placements.get(placement).position());
            }

            Bounds bounds = Bounds.around(points);
            Point middle = bounds.centre();
            for (int placement = part[0]; placement < part[1]; placement++)
            {
                AtomPlacement atom = placements.get(placement);
                placements.set(placement, atom.at(atom.position().translate(-middle.x(), -middle.y())));
            }
            frames.add(new FragmentFrame(part[2], new Bounds(
                bounds.minX() - middle.x(), bounds.minY() - middle.y(), bounds.maxX() - middle.x(), bounds.maxY() - middle.y())));
        }
        frames.sort(Comparator.comparingInt(FragmentFrame::index));
        return frames;
    }

    private int place(Atom atom, Point position)
    {
        int index = indexOf(atom);
        placed[index] = true;
        positions[index] = position;
        int condensed = options.effectiveHydrogens() == HydrogenStyle.CONDENSED ? molecule.totalHydrogenCount(atom) : 0;
        placementOfAtom[index] = addPlacement(
            atom.element(), atom.isotope(), atom.charge(), condensed, atom.aromatic(), OptionalInt.of(index), position);
        return placementOfAtom[index];
    }

    private int addPlacement(String element, OptionalInt isotope, int charge, int hydrogens, boolean aromatic, OptionalInt sourceAtom, Point position)
    {
        int index = placements.size();
        placements.add(new AtomPlacement(index, element, isotope, charge, hydrogens, aromatic, false, sourceAtom, 0, position));
        return index;
    }

    private void addBond(int first, int second, BondOrder order)
    {
        addBond(first, second, order, OptionalInt.empty());
    }

    private void addBond(int first, int second, Bond bond)
    {
        addBond(first, second, bond.order(), OptionalInt.of(bondIndices.get(bond)));
    }

    private void addBond(int first, int second, BondOrder order, OptionalInt sourceBond)
    {
        bondsByPair.put(pairOf(first, second), bonds.size());
        bonds.add(new BondPlacement(first, second, order, BondStyle.PLAIN, sourceBond));
    }

    /** A key for a pair of placements, the same whichever way round they are given. */
    private static long pairOf(int first, int second)
    {
        return ((long) Math.min(first, second) << Integer.SIZE) | Math.max(first, second);
    }

    private int indexOf(Atom atom)
    {
        return indices.get(atom);
    }

    /**
     * An atom waiting to have its neighbours placed.
     *
     * @param parent the atom the walk arrived from, {@code null} at the start
     * @param parentBond the bond the walk arrived on, {@code null} at the start
     * @param backAngle direction of {@code parent}, {@link Double#NaN} if none
     * @param zigzagSign which way a zig-zag chain turns here, alternating along the chain
     */
    private record Walk(Atom atom, Atom parent, Bond parentBond, double backAngle, int zigzagSign)
    {
    }

    /**
     * A substituent at one end of a double bond that its configuration is measured from.
     *
     * @param atom the substituent's atom index, or {@link StereoDeclaration#IMPLICIT_HYDROGEN}
     * @param side {@code 1} or {@code -1} for the side of the double bond
     */
    private record Reference(int atom, int side)
    {
    }
}
