package com.ruben.chemistry.util;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;

/**
 * A maximum-cardinality matching of an undirected graph, by Edmonds' blossom algorithm.
 *
 * <p>Alternating trees grow from unmatched vertices and augment along paths between them, with odd cycles contracted into blossoms.
 */
public final class MaximumMatching
{
    /** The absence of a partner, parent or vertex. */
    public static final int NONE = -1;

    private final List<List<Integer>> neighbours;

    private final int[] partnerOf;

    private final int[] parentOf;

    /** The vertex each one has been contracted into, itself until a blossom takes it in. */
    private final int[] baseOf;

    private final boolean[] reached;

    private final boolean[] inBlossom;

    private MaximumMatching(List<List<Integer>> neighbours)
    {
        this.neighbours = neighbours;
        int order = neighbours.size();
        this.partnerOf = new int[order];
        this.parentOf = new int[order];
        this.baseOf = new int[order];
        this.reached = new boolean[order];
        this.inBlossom = new boolean[order];
        Arrays.fill(partnerOf, NONE);
    }

    /**
     * Matches as many vertices as possible.
     *
     * @param neighbours each vertex's neighbours by index, which must be symmetric
     * @return the vertex each one is matched to, or {@link #NONE} if unmatched
     */
    public static int[] of(List<List<Integer>> neighbours)
    {
        MaximumMatching matching = new MaximumMatching(neighbours);
        matching.run();
        return matching.partnerOf;
    }

    /** Returns whether the matching leaves no vertex unmatched. */
    public static boolean isPerfect(int[] partnerOf)
    {
        return Arrays.stream(partnerOf).noneMatch(partner -> partner == NONE);
    }

    /** Grows the matching until no augmenting path is left. */
    private void run()
    {
        for (int root = 0; root < partnerOf.length; root++)
        {
            if (partnerOf[root] == NONE)
            {
                int tip = augmentingPathFrom(root);
                if (tip != NONE)
                {
                    augmentAlong(tip);
                }
            }
        }
    }

    /**
     * Searches for an alternating path from an unmatched vertex to another, contracting odd cycles on the way.
     *
     * @return the unmatched vertex the path ends at, or {@link #NONE} if there is none
     */
    private int augmentingPathFrom(int root)
    {
        Arrays.fill(reached, false);
        Arrays.fill(parentOf, NONE);
        Arrays.setAll(baseOf, vertex -> vertex);
        reached[root] = true;

        Deque<Integer> pending = new ArrayDeque<>();
        pending.add(root);
        while (!pending.isEmpty())
        {
            int vertex = pending.poll();
            for (int next : neighbours.get(vertex))
            {
                // an edge inside a blossom or a matched edge cannot grow the tree
                if (baseOf[vertex] == baseOf[next] || partnerOf[vertex] == next)
                {
                    continue;
                }
                if (next == root || (partnerOf[next] != NONE && parentOf[partnerOf[next]] != NONE))
                {
                    contractBlossom(vertex, next, pending);
                }
                else if (parentOf[next] == NONE)
                {
                    parentOf[next] = vertex;
                    if (partnerOf[next] == NONE)
                    {
                        return next;
                    }
                    reached[partnerOf[next]] = true;
                    pending.add(partnerOf[next]);
                }
            }
        }
        return NONE;
    }

    /**
     * Contracts the odd cycle closed by an edge into the vertex where its two sides meet.
     *
     * @param pending the search queue, joined by every vertex newly taken into the blossom
     */
    private void contractBlossom(int vertex, int next, Deque<Integer> pending)
    {
        int meeting = meetingPointOf(vertex, next);
        Arrays.fill(inBlossom, false);
        markUpTo(vertex, meeting, next);
        markUpTo(next, meeting, vertex);
        for (int other = 0; other < partnerOf.length; other++)
        {
            if (inBlossom[baseOf[other]])
            {
                baseOf[other] = meeting;
                if (!reached[other])
                {
                    reached[other] = true;
                    pending.add(other);
                }
            }
        }
    }

    /** Returns the vertex nearest the root that both ends' paths back to it pass through. */
    private int meetingPointOf(int first, int second)
    {
        boolean[] onPath = new boolean[partnerOf.length];
        int vertex = first;
        while (true)
        {
            vertex = baseOf[vertex];
            onPath[vertex] = true;
            if (partnerOf[vertex] == NONE)
            {
                break;
            }
            vertex = parentOf[partnerOf[vertex]];
        }

        vertex = second;
        while (true)
        {
            vertex = baseOf[vertex];
            if (onPath[vertex])
            {
                return vertex;
            }
            vertex = parentOf[partnerOf[vertex]];
        }
    }

    /** Points each vertex from the closing edge up to the meeting point back towards that edge. */
    private void markUpTo(int from, int meeting, int towards)
    {
        int vertex = from;
        int child = towards;
        while (baseOf[vertex] != meeting)
        {
            inBlossom[baseOf[vertex]] = true;
            inBlossom[baseOf[partnerOf[vertex]]] = true;
            parentOf[vertex] = child;
            child = partnerOf[vertex];
            vertex = parentOf[partnerOf[vertex]];
        }
    }

    /** Flips matched and unmatched edges along the augmenting path ending at the tip. */
    private void augmentAlong(int tip)
    {
        int vertex = tip;
        while (vertex != NONE)
        {
            int parent = parentOf[vertex];
            int next = partnerOf[parent];
            partnerOf[vertex] = parent;
            partnerOf[parent] = vertex;
            vertex = next;
        }
    }
}
