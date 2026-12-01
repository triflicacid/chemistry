package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.core.Atom;
import com.ruben.chemistry.core.Bond;
import com.ruben.chemistry.core.BondOrder;
import com.ruben.chemistry.core.Hydrogens;
import com.ruben.chemistry.core.Molecule;
import com.ruben.chemistry.server.molecule.Camera;
import com.ruben.chemistry.server.molecule.StoredMolecule;
import com.ruben.chemistry.server.studio.EditHistory.Edit;
import com.ruben.chemistry.smiles.SmilesWriter;
import com.ruben.chemistry.space.BondMotion;
import com.ruben.chemistry.space.Pose;
import com.ruben.chemistry.space.Structure3D;
import com.ruben.chemistry.space.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/** One open Molecular Studio workspace. */
public final class StudioSession
{
    public static final int DEFAULT_CONFORMERS = 1;
    public static final int MAX_CONFORMERS = 20;
    public static final int MAX_UNDO = 200;
    private static final double SNAP_DISTANCE = 1e-9;
    private static final double MOVE_RESOLUTION = 1e-6;

    /** One atom to put somewhere; {@code position} is in ångström. */
    public record Move(String atomId, Vec3 position)
    {
    }

    /**
     * What an undo or redo did.
     *
     * @param pose where the molecule now sits, or {@code null} if the step did not move it as a whole
     */
    public record Applied(long version, Map<String, Vec3> moved, Pose pose, boolean graph)
    {
        public Applied(long version, Map<String, Vec3> moved, Pose pose)
        {
            this(version, moved, pose, false);
        }
    }

    /** What an edit that added atoms or bonds made, by name. */
    public record Created(Applied applied, List<String> atoms, List<String> bonds)
    {
    }

    /** @param positions in ångström in the molecule's own frame, in the order of the molecule's atoms */
    public record Snapshot(long version, List<Vec3> positions)
    {
    }

    /**
     * What an optimisation is made from, taken at one version.
     *
     * @param structure sites numbered as {@code sites}
     * @param lockedSites the sites of {@code structure} to leave where they are
     * @param sites the atom of each site, in site order
     */
    public record OptimisationInput(long version, Structure3D structure, Set<Integer> lockedSites, List<String> sites)
    {
    }

    /** One edit as the history lists it; {@code at} is when it was made. */
    public record HistoryEntry(String label, long at)
    {
    }

    /**
     * @param entries earliest first, including undone ones
     * @param position how many are in effect
     */
    public record History(List<HistoryEntry> entries, int position)
    {
    }

    private final String sessionId;
    private final String sourceMoleculeId;
    private volatile Molecule molecule;
    private volatile Map<Atom, String> atomIds;
    private volatile Map<Set<String>, String> bondIds;
    private final Map<String, Vec3> geometry;
    private final Set<String> wasImplicit;
    private final double strain;

    /** Atoms and bonds that refuse an edit. */
    private final Set<String> locked = new LinkedHashSet<>();

    /** The molecule this session last saved, or null if it has saved none. */
    private String savedMoleculeId;

    /** The graph as saving stores it, or null until saving first asks for it and after the graph changes. */
    private StructureExport export;

    private final EditHistory edits = new EditHistory(MAX_UNDO);

    /** What the history puts an edit's changes into. */
    private final EditHistory.Target target = new EditHistory.Target()
    {
        @Override
        public void putPositions(Map<String, Vec3> positions)
        {
            geometry.putAll(positions);
        }

        @Override
        public void setPose(Pose to)
        {
            drag.setPose(to);
        }

        @Override
        public void restoreGraph(Graph graph)
        {
            restore(graph);
        }

        @Override
        public void requireUnlocked(Collection<String> atomIds)
        {
            StudioSession.this.requireUnlocked(atomIds);
        }
    };

    /** Where the atoms are, where the molecule sits, and the edit of them that is in progress. */
    private final Drag drag;

    /** Where the client's camera is, or null if it has never said. It is not part of the version, and is never undone. */
    private Camera camera;

    /** Where the names of atoms and bonds come from, so that a name is never used twice. */
    private final Names names;

    private long version = 1;
    private String smiles;
    private long smilesVersion;

    /** @param camera {@code null} if the client has never said */
    StudioSession(
            String sessionId,
            String sourceMoleculeId,
            Graph graph,
            Set<String> wasImplicit,
            double strain,
            Names names,
            Set<String> locked,
            Pose pose,
            Camera camera,
            long version)
    {
        this.sessionId = sessionId;
        this.sourceMoleculeId = sourceMoleculeId;
        this.molecule = graph.molecule();
        this.atomIds = graph.atomIds();
        this.bondIds = graph.bondIds();
        this.geometry = graph.geometry();
        this.wasImplicit = wasImplicit;
        this.strain = strain;
        this.names = names;
        this.locked.addAll(locked);
        this.drag = new Drag(geometry, this.locked, pose);
        this.camera = camera;
        this.version = version;
    }

    /**
     * Opens a workspace on a stored molecule, at version 1.
     *
     * @param conformers how many to embed if the molecule has no shape yet
     * @throws IllegalArgumentException if {@code conformers} is outside 1 to {@link #MAX_CONFORMERS}
     * @throws IllegalStateException if no shape could be embedded, or it does not match the atoms one for one
     */
    public static StudioSession open(String sessionId, StoredMolecule source, int conformers)
    {
        return SessionFactory.open(sessionId, source, conformers);
    }

    /**
     * Rebuilds the session on a different molecule, one version on.
     *
     * @param molecule its hydrogens may still be counts
     * @throws IllegalArgumentException if {@code conformers} is outside 1 to {@link #MAX_CONFORMERS}
     * @throws IllegalStateException if no shape could be embedded, or it does not match the atoms one for one
     */
    public StudioSession rebuilt(Molecule molecule, int conformers)
    {
        return SessionFactory.rebuilt(this, molecule, conformers);
    }

    /** @throws StudioEditException with {@code UNKNOWN_ID} for an unknown atom, {@code LOCKED}, or {@code INVALID_MESSAGE} for a non-finite position */
    public synchronized long move(List<Move> moves, boolean commit)
    {
        boolean moved = drag.move(moves);
        return finish(moved, commit);
    }

    /**
     * Puts the molecule somewhere in the scene as one rigid body.
     *
     * @param to the full pose, not a change to the current one
     * @throws StudioEditException with {@code INVALID_MESSAGE} if the pose is not finite or its rotation has no length
     */
    public synchronized long transform(Pose to, boolean commit)
    {
        boolean moved = drag.transform(to);
        return finish(moved, commit);
    }

    /** Ends a change of positions: commits the drag if the change ends it, and counts a change as a version. */
    private long finish(boolean moved, boolean commit)
    {
        if (commit)
        {
            drag.commit().ifPresent(edits::file);
        }

        if (moved)
        {
            version++;
        }

        return version;
    }

    /** @throws StudioEditException with {@code UNKNOWN_ID} for an unknown atom */
    public synchronized long lock(Collection<String> atomIds, boolean lock)
    {
        for (String id : atomIds)
        {
            if (!geometry.containsKey(id))
            {
                throw new StudioEditException("UNKNOWN_ID", "This session holds no atom '" + id + "'");
            }
        }

        boolean changed = false;
        for (String id : atomIds)
        {
            changed |= lock ? locked.add(id) : locked.remove(id);
        }

        if (changed)
        {
            version++;
        }

        return version;
    }

    /** @throws StudioEditException with {@code BUSY} if an edit is in progress */
    public synchronized OptimisationInput beginOptimisation()
    {
        if (editing())
        {
            throw new StudioEditException("BUSY", "An edit is still in progress, so the structure cannot be optimised yet");
        }

        StructureExport stored = export();
        return new OptimisationInput(version, stored.structure(geometry), Set.copyOf(stored.lockedSites(locked)), List.copyOf(stored.sites()));
    }

    /**
     * Puts the atoms where an optimisation of an earlier version left them.
     *
     * @return what changed, or empty if the session has moved on from {@code fromVersion}
     */
    public synchronized Optional<Applied> optimised(long fromVersion, Map<String, Vec3> positions)
    {
        if (version != fromVersion)
        {
            return Optional.empty();
        }

        List<Move> moves = new ArrayList<>();
        positions.forEach((id, position) ->
        {
            Vec3 from = geometry.get(id);
            if (from != null && !locked.contains(id) && from.minus(position).length() > MOVE_RESOLUTION)
            {
                moves.add(new Move(id, position));
            }
        });

        if (moves.isEmpty())
        {
            return Optional.of(new Applied(version, Map.of(), null));
        }

        drag.label("Optimise");
        long next = move(moves, true);
        Map<String, Vec3> moved = new LinkedHashMap<>();
        moves.forEach(move -> moved.put(move.atomId(), move.position()));
        return Optional.of(new Applied(next, moved, null));
    }

    /**
     * @param length in ångström
     * @param heldId the atom of the bond to leave where it is, or {@code null} to hold neither
     * @throws StudioEditException with {@code UNKNOWN_ID}, {@code INVALID_EDIT} (bad length or held atom) or {@code LOCKED}
     */
    public synchronized Applied setBondLength(String bondId, double length, String heldId, boolean commit)
    {
        Graph graph = view();
        Bond bond = graph.bondNamed(bondId);
        Atom held = heldId == null ? null : graph.atomNamed(heldId);
        return reshape(() -> BondMotion.withLength(molecule, bond, this::baselineOf, length, held), commit, "Set bond length");
    }

    /**
     * @param degrees in degrees
     * @param heldId the atom of the bond whose side stays where it is, or {@code null} to hold neither
     * @throws StudioEditException with {@code UNKNOWN_ID}, {@code INVALID_EDIT} (ring bond, bad atoms or held atom) or {@code LOCKED}
     */
    public synchronized Applied setBondTorsion(String bondId, String fromId, String toId, double degrees, String heldId, boolean commit)
    {
        Graph graph = view();
        Bond bond = graph.bondNamed(bondId);
        Atom from = graph.atomNamed(fromId);
        Atom to = graph.atomNamed(toId);
        Atom held = heldId == null ? null : graph.atomNamed(heldId);
        return reshape(() -> BondMotion.withTorsion(molecule, bond, from, to, this::baselineOf, degrees, held), commit, "Set torsion");
    }

    /**
     * @param degrees in degrees
     * @param heldId {@code fromId} or {@code toId}, or {@code null} to hold neither
     * @throws StudioEditException with {@code UNKNOWN_ID}, {@code INVALID_EDIT} (bad angle, atoms or ring bond) or {@code LOCKED}
     */
    public synchronized Applied setAngle(String centreId, String fromId, String toId, double degrees, String heldId, boolean commit)
    {
        Graph graph = view();
        Atom centre = graph.atomNamed(centreId);
        Atom from = graph.atomNamed(fromId);
        Atom to = graph.atomNamed(toId);
        Atom held = heldId == null ? null : graph.atomNamed(heldId);
        return reshape(() -> BondMotion.withAngle(molecule, centre, from, to, this::baselineOf, degrees, held), commit, "Set angle");
    }

    /**
     * @param element {@code null} to leave it as it is
     * @param charge 0 is no charge; {@code null} to leave it as it is
     * @param isotope mass number, 0 for natural abundance; {@code null} to leave it as it is
     * @throws StudioEditException with {@code UNKNOWN_ID}, {@code LOCKED}, {@code BUSY} or {@code INVALID_EDIT}
     */
    public synchronized Applied setAtom(String atomId, String element, Integer charge, Integer isotope)
    {
        return commit(editor().setAtom(atomId, element, charge, isotope));
    }

    /**
     * @param attachToId the atom to bond it to, or {@code null} for a free atom
     * @param order {@code null} for single
     * @param position in ångström in the molecule's own frame
     * @throws StudioEditException with {@code UNKNOWN_ID}, {@code LOCKED}, {@code BUSY}, {@code INVALID_EDIT} or {@code INVALID_MESSAGE}
     */
    public synchronized Created addAtom(String element, String attachToId, BondOrder order, Vec3 position)
    {
        return created(editor().addAtom(element, attachToId, order, position));
    }

    /**
     * @param order {@code null} for single
     * @throws StudioEditException with {@code UNKNOWN_ID}, {@code LOCKED}, {@code BUSY} or {@code INVALID_EDIT}
     */
    public synchronized Created addBond(String firstId, String secondId, BondOrder order)
    {
        return created(editor().addBond(firstId, secondId, order));
    }

    /**
     * Gives a bond an order.
     *
     * @throws StudioEditException as {@link #setBondOrders}
     */
    public synchronized Applied setBondOrder(String bondId, BondOrder order)
    {
        return setBondOrders(List.of(bondId), order);
    }

    /** @throws StudioEditException with {@code UNKNOWN_ID}, {@code LOCKED}, {@code BUSY}, {@code INVALID_EDIT} or {@code INVALID_MESSAGE} */
    public synchronized Applied setBondOrders(Collection<String> bondIds, BondOrder order)
    {
        return commit(editor().setBondOrders(bondIds, order));
    }

    /**
     * @param hydrogens whether to also delete each hydrogen bonded only to a deleted atom
     * @throws StudioEditException with {@code UNKNOWN_ID}, {@code LOCKED}, {@code BUSY} or {@code INVALID_EDIT}
     */
    public synchronized Applied deleteAtoms(Collection<String> ids, boolean hydrogens)
    {
        return commit(editor().deleteAtoms(ids, hydrogens));
    }

    /** @throws StudioEditException with {@code UNKNOWN_ID}, {@code LOCKED}, {@code BUSY} or {@code INVALID_EDIT} */
    public synchronized Applied deleteBonds(Collection<String> ids)
    {
        return commit(editor().deleteBonds(ids));
    }

    /** @throws StudioEditException with {@code UNKNOWN_ID}, {@code LOCKED}, {@code BUSY} or {@code INVALID_EDIT} */
    public synchronized Created fillValences(Collection<String> ids)
    {
        return created(editor().fillValences(ids));
    }

    /** An editor of the graph as it is now. */
    private GraphEditor editor()
    {
        return new GraphEditor(view(), locked, names, this::requireIdle);
    }

    /** The graph as it is, which changes as the session does. */
    private Graph view()
    {
        return new Graph(molecule, atomIds, bondIds, geometry);
    }

    /** Whether an edit of positions is in progress. */
    private boolean editing()
    {
        return drag.active();
    }

    /** @throws StudioEditException with {@code BUSY} if an edit of positions is in progress */
    private void requireIdle()
    {
        if (editing())
        {
            throw new StudioEditException("BUSY", "An edit is still in progress, so the structure cannot be changed yet");
        }
    }

    /** What the edit did, which is nothing if it was empty. */
    private Applied commit(Optional<GraphEditor.Result> edit)
    {
        return edit.map(this::commit).orElseGet(() -> new Applied(version, Map.of(), null));
    }

    /** What the edit made, which is nothing if it was empty. */
    private Created created(Optional<GraphEditor.Result> edit)
    {
        return edit.map(this::created).orElseGet(() -> new Created(new Applied(version, Map.of(), null), List.of(), List.of()));
    }

    private Created created(GraphEditor.Result edit)
    {
        return new Created(commit(edit), edit.atoms(), edit.bonds());
    }

    /** Makes the graph an edit worked out the working one and files the change as one edit. */
    private Applied commit(GraphEditor.Result edit)
    {
        Graph before = graph();
        restore(edit.after());
        edits.file(new Edit(Map.of(), Map.of(), null, null, before, graph(), edit.touched(), edit.label(), System.currentTimeMillis()));
        return new Applied(++version, Map.of(), null, true);
    }

    /**
     * Applies the moves a bond edit works out, relative to where the atoms were before the edit in progress began.
     *
     * @param plan refuses by throwing {@link IllegalArgumentException}
     * @throws StudioEditException with {@code INVALID_EDIT} if the plan refused, or {@code LOCKED}
     */
    private Applied reshape(Supplier<Map<Atom, Vec3>> plan, boolean commit, String label)
    {
        Map<Atom, Vec3> placed;
        try
        {
            placed = plan.get();
        }
        catch (IllegalArgumentException refused)
        {
            throw new StudioEditException("INVALID_EDIT", refused.getMessage());
        }

        Graph graph = view();
        List<Move> moves = new ArrayList<>();
        for (Atom atom : molecule.atoms())
        {
            Vec3 baseline = baselineOf(atom);
            Vec3 to = placed.get(atom);
            if (to == null && drag.hasMoved(atomIds.get(atom)))
            {
                to = baseline;
            }
            else if (to != null && to.distanceTo(baseline) < SNAP_DISTANCE)
            {
                // arithmetic leaves a trace of error, and an atom that has not moved must be exactly where it was
                to = baseline;
            }

            if (to != null && !to.equals(graph.positionOf(atom)))
            {
                moves.add(new Move(atomIds.get(atom), to));
            }
        }
        drag.label(label);
        long next = move(moves, commit);
        Map<String, Vec3> moved = new LinkedHashMap<>();
        moves.forEach(move -> moved.put(move.atomId(), move.position()));
        return new Applied(next, moved, null);
    }

    /** Where an atom was before the edit in progress began, or where it is if the edit has not moved it. */
    private Vec3 baselineOf(Atom atom)
    {
        return drag.baselineOf(atomIds.get(atom));
    }

    /** @throws StudioEditException with {@code LOCKED} if any of the atoms is locked */
    private void requireUnlocked(Collection<String> atomIds)
    {
        for (String id : atomIds)
        {
            if (locked.contains(id))
            {
                throw new StudioEditException("LOCKED", "Atom " + id + " is locked against edits");
            }
        }
    }

    /** @throws StudioEditException with {@code NOTHING_TO_UNDO}, or {@code LOCKED} if an atom it would move is locked since */
    public synchronized Applied undo()
    {
        if (editing())
        {
            return cancelEdit();
        }

        Edit edit = edits.undo(target);
        return new Applied(++version, edit.before(), edit.poseBefore(), edit.graphBefore() != null);
    }

    /** @throws StudioEditException with {@code NOTHING_TO_REDO}, or {@code LOCKED} if an atom it would move is locked since */
    public synchronized Applied redo()
    {
        Edit edit = edits.redo(target);
        return new Applied(++version, edit.after(), edit.poseAfter(), edit.graphAfter() != null);
    }

    /** @throws StudioEditException with {@code LOCKED} if an atom it moved is locked since */
    private Applied cancelEdit()
    {
        Drag.Cancelled cancelled = drag.cancel();
        return new Applied(++version, cancelled.moved(), cancelled.pose());
    }

    /** What each edit did, and how many of them are in effect. */
    public synchronized History history()
    {
        List<HistoryEntry> entries = edits.all().stream().map(edit -> new HistoryEntry(edit.label(), edit.at())).toList();
        return new History(entries, edits.position());
    }

    /** Forgets every edit, done or undone, leaving the atoms where they are; the version after it moved no atom. */
    public synchronized Applied clearHistory()
    {
        edits.clear();
        return new Applied(++version, Map.of(), null);
    }

    /**
     * Undoes or redoes edits until exactly {@code position} are in effect.
     *
     * @param position from 0 to the length of {@link #history()}
     * @param discard whether to forget the edits after {@code position}
     * @throws StudioEditException with {@code INVALID_EDIT} for a bad position, or {@code LOCKED}, in which case nothing changes
     */
    public synchronized Applied rewind(int position, boolean discard)
    {
        edits.validate(position, target);

        Map<String, Vec3> moved = new LinkedHashMap<>();
        Pose posed = null;
        if (editing())
        {
            Applied cancelled = cancelEdit();
            moved.putAll(cancelled.moved());
            posed = cancelled.pose();
        }

        EditHistory.Rewound rewound = edits.rewind(position, discard, target);
        version += rewound.steps();
        moved.putAll(rewound.moved());
        posed = rewound.pose() != null ? rewound.pose() : posed;

        moved.replaceAll((id, ignored) -> geometry.get(id));
        return new Applied(version, moved, posed == null ? null : drag.pose(), rewound.graph());
    }

    /** The working graph with its hydrogens taken back into counts, which is how it is stored. */
    public synchronized Molecule collapsed()
    {
        return export().collapsed();
    }

    /** The working geometry as the structure of {@link #collapsed()}, which saving stores; positions are the working ones, not recentred. */
    public synchronized Structure3D structure()
    {
        return export().structure(geometry);
    }

    /** The working geometry at one version, with which atom each of its sites is, taken together so that they agree. */
    public record Described(long version, Structure3D structure, List<String> sites)
    {
    }

    /** Takes the geometry as it is now, so that something calculated from it can be given back to the atoms it is of. */
    public synchronized Described describe()
    {
        StructureExport stored = export();
        return new Described(version, stored.structure(geometry), List.copyOf(stored.sites()));
    }

    /** The position in {@link #structure()} of each locked atom, which survives the session's identifiers being issued afresh. */
    public synchronized Set<Integer> lockedSites()
    {
        return export().lockedSites(locked);
    }

    /** The graph as saving stores it, worked out the first time it is needed after the graph changes. */
    private StructureExport export()
    {
        if (export == null)
        {
            export = StructureExport.of(view(), strain);
        }
        return export;
    }

    /** Notes the stored molecule that holds this session's work. */
    public synchronized void saved(String moleculeId)
    {
        this.savedMoleculeId = moleculeId;
    }

    public synchronized boolean canUndo()
    {
        return edits.canUndo() || editing();
    }

    public synchronized boolean canRedo()
    {
        return edits.canRedo();
    }

    /** The graph as it is now, copied so that it keeps its state as the session changes. */
    private Graph graph()
    {
        return new Graph(molecule, new IdentityHashMap<>(atomIds), new LinkedHashMap<>(bondIds), new LinkedHashMap<>(geometry));
    }

    /** Makes a graph the working one, and forgets what was worked out from the one it replaces. */
    private void restore(Graph graph)
    {
        molecule = graph.molecule();
        atomIds = new IdentityHashMap<>(graph.atomIds());
        bondIds = new LinkedHashMap<>(graph.bondIds());
        geometry.clear();
        geometry.putAll(graph.geometry());
        // a lock on an atom that is gone has nothing left to refuse
        locked.retainAll(geometry.keySet());
        export = null;
    }

    /** What this session is called, for the lifetime of the session only. */
    public String sessionId()
    {
        return sessionId;
    }

    public String sourceMoleculeId()
    {
        return sourceMoleculeId;
    }

    /** The ID of the molecule this session last saved, or {@code null} if it has saved none. */
    public String savedMoleculeId()
    {
        return savedMoleculeId;
    }

    /** The working graph, whose hydrogens are all atoms. */
    public Molecule molecule()
    {
        return molecule;
    }

    /** The atoms' positions as they are now, with the version they are at. */
    public synchronized Snapshot snapshot()
    {
        return new Snapshot(version, molecule.atoms().stream().map(atom -> geometry.get(atomIds.get(atom))).toList());
    }

    /** How many mutations this session has applied, counting from 1. */
    public synchronized long version()
    {
        return version;
    }

    public synchronized Pose pose()
    {
        return drag.pose();
    }

    /** Where the client's camera is, or empty if it has never said. */
    public synchronized Optional<Camera> camera()
    {
        return Optional.ofNullable(camera);
    }

    public synchronized void setCamera(Camera camera)
    {
        this.camera = camera;
    }

    /** The strain of the shape this session was opened with. */
    public double strain()
    {
        return strain;
    }

    /** The SMILES of the working graph, in its own atom order, with its hydrogens taken back into counts. */
    public String smiles()
    {
        if (smiles == null || smilesVersion != version)
        {
            smiles = SmilesWriter.write(Hydrogens.asCounts(molecule));
            smilesVersion = version;
        }

        return smiles;
    }

    /** @throws IllegalArgumentException if the atom is not part of this session */
    public String atomId(Atom atom)
    {
        String id = atomIds.get(atom);
        if (id == null)
        {
            throw new IllegalArgumentException("The atom is not part of this session: " + atom);
        }

        return id;
    }

    /** @throws IllegalArgumentException if either of its atoms is not part of this session */
    public String bondId(Bond bond)
    {
        String id = bondIds.get(Graph.endpoints(atomIds, bond));
        if (id == null)
        {
            throw new IllegalArgumentException("The bond is not part of this session: " + bond);
        }

        return id;
    }

    /**
     * Where an atom is, in ångström.
     *
     * @throws IllegalArgumentException if this session holds no such atom
     */
    public Vec3 positionOf(String atomId)
    {
        Vec3 position = geometry.get(atomId);
        if (position == null)
        {
            throw new IllegalArgumentException("This session holds no atom '" + atomId + "'");
        }

        return position;
    }

    /** Whether the atom is a hydrogen the source molecule counted rather than wrote. */
    public boolean wasImplicit(String atomId)
    {
        return wasImplicit.contains(atomId);
    }

    /** The atoms and bonds that refuse an edit. */
    public Set<String> locked()
    {
        return Collections.unmodifiableSet(locked);
    }
}
