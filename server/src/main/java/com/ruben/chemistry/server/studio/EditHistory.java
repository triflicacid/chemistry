package com.ruben.chemistry.server.studio;

import com.ruben.chemistry.space.Pose;
import com.ruben.chemistry.space.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A session's committed edits, with those undone kept for redo. */
final class EditHistory
{
    /**
     * One committed edit.
     *
     * @param poseBefore {@code null} if the edit did not move the molecule as a whole
     * @param poseAfter {@code null} under the same condition
     * @param graphBefore {@code null} if the edit did not change the graph
     * @param graphAfter {@code null} under the same condition
     * @param graphAtoms atoms whose attributes changed, which refuse undo or redo if locked
     * @param at epoch milliseconds
     */
    record Edit(
            Map<String, Vec3> before,
            Map<String, Vec3> after,
            Pose poseBefore,
            Pose poseAfter,
            Graph graphBefore,
            Graph graphAfter,
            Set<String> graphAtoms,
            String label,
            long at)
    {
        /** Atoms the step would change, by position or attributes. */
        Set<String> touched(boolean undoing)
        {
            Set<String> atoms = new LinkedHashSet<>(undoing ? before.keySet() : after.keySet());
            atoms.addAll(graphAtoms);
            return atoms;
        }
    }

    /** What an edit's changes are put into. */
    interface Target
    {
        void putPositions(Map<String, Vec3> positions);

        void setPose(Pose pose);

        void restoreGraph(Graph graph);

        /** @throws StudioEditException with {@code LOCKED} if any of them is locked */
        void requireUnlocked(Collection<String> atomIds);
    }

    /** @param pose {@code null} if no step moved the molecule as a whole */
    record Rewound(Map<String, Vec3> moved, Pose pose, boolean graph, int steps)
    {
    }

    /** Edits in effect, the latest last. */
    private final Deque<Edit> done = new ArrayDeque<>();

    /** Undone edits, the next to redo last. */
    private final Deque<Edit> undone = new ArrayDeque<>();

    private final int limit;

    /** Drops the oldest edits beyond {@code limit}. */
    EditHistory(int limit)
    {
        this.limit = limit;
    }

    /** Adds an edit, discarding the redo stack. */
    void file(Edit edit)
    {
        done.addLast(edit);
        undone.clear();
        while (done.size() > limit)
        {
            done.pollFirst();
        }
    }

    /**
     * @throws StudioEditException with {@code NOTHING_TO_UNDO} if there is none, and {@code LOCKED} if an atom it would
     *     change has been locked since, leaving the edit in effect
     */
    Edit undo(Target target)
    {
        Edit edit = done.peekLast();
        if (edit == null)
        {
            throw new StudioEditException("NOTHING_TO_UNDO", "There is nothing to undo");
        }
        target.requireUnlocked(edit.touched(true));

        done.removeLast();

        target.putPositions(edit.before());
        if (edit.poseBefore() != null)
        {
            target.setPose(edit.poseBefore());
        }
        if (edit.graphBefore() != null)
        {
            target.restoreGraph(edit.graphBefore());
        }
        undone.addLast(edit);
        return edit;
    }

    /**
     * @throws StudioEditException with {@code NOTHING_TO_REDO} if there is none, and {@code LOCKED} if an atom it would
     *     change has been locked since, leaving the edit undone
     */
    Edit redo(Target target)
    {
        Edit edit = undone.peekLast();
        if (edit == null)
        {
            throw new StudioEditException("NOTHING_TO_REDO", "There is nothing to redo");
        }
        target.requireUnlocked(edit.touched(false));

        undone.removeLast();

        target.putPositions(edit.after());
        if (edit.poseAfter() != null)
        {
            target.setPose(edit.poseAfter());
        }
        if (edit.graphAfter() != null)
        {
            target.restoreGraph(edit.graphAfter());
        }
        done.addLast(edit);
        return edit;
    }

    /**
     * @param position how many edits would be in effect
     * @throws StudioEditException with {@code INVALID_EDIT} if there is no such position, and {@code LOCKED} if an atom
     *     a step would change is locked
     */
    void validate(int position, Target target)
    {
        if (position < 0 || position > size())
        {
            throw new StudioEditException("INVALID_EDIT", "There is no point " + position + " in a history of " + size() + " edits");
        }

        boolean undoing = position < done.size();
        for (Edit edit : crossedTo(position))
        {
            target.requireUnlocked(edit.touched(undoing));
        }
    }

    /** @param discard whether to forget the edits after {@code position}, which can then not be redone */
    Rewound rewind(int position, boolean discard, Target target)
    {
        Map<String, Vec3> moved = new LinkedHashMap<>();
        Pose posed = null;
        boolean regraphed = false;
        int steps = 0;

        while (done.size() > position)
        {
            Edit edit = undo(target);
            moved.putAll(edit.before());
            posed = edit.poseBefore() != null ? edit.poseBefore() : posed;
            regraphed |= edit.graphBefore() != null;
            steps++;
        }
        while (done.size() < position)
        {
            Edit edit = redo(target);
            moved.putAll(edit.after());
            posed = edit.poseAfter() != null ? edit.poseAfter() : posed;
            regraphed |= edit.graphAfter() != null;
            steps++;
        }

        if (discard)
        {
            undone.clear();
        }

        return new Rewound(moved, posed, regraphed, steps);
    }

    int position()
    {
        return done.size();
    }

    /** Counts undone edits too. */
    int size()
    {
        return done.size() + undone.size();
    }

    /** Earliest first, including undone edits. */
    List<Edit> all()
    {
        List<Edit> all = new ArrayList<>(done);
        List<Edit> later = new ArrayList<>(undone);
        Collections.reverse(later);
        all.addAll(later);
        return all;
    }

    boolean canUndo()
    {
        return !done.isEmpty();
    }

    boolean canRedo()
    {
        return !undone.isEmpty();
    }

    void clear()
    {
        done.clear();
        undone.clear();
    }

    /** The edits crossed in going to {@code position}, in history order. */
    private List<Edit> crossedTo(int position)
    {
        List<Edit> all = all();
        return position < done.size() ? all.subList(position, done.size()) : all.subList(done.size(), position);
    }
}
