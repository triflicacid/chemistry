package com.ruben.chemistry.util;

/** A union-find over a fixed number of elements, numbered from zero. */
public final class DisjointSet
{
    /** The parent of each element, itself at a root. */
    private final int[] parent;

    /** An upper bound on the height of the tree under each element. */
    private final byte[] rank;

    /**
     * Creates a set with each element in a set of its own.
     *
     * @throws IllegalArgumentException if {@code size} is negative
     */
    public DisjointSet(int size)
    {
        if (size < 0)
        {
            throw new IllegalArgumentException("Size must not be negative");
        }

        this.parent = new int[size];
        this.rank = new byte[size];

        for (int element = 0; element < size; element++)
        {
            parent[element] = element;
        }
    }

    /**
     * Merges the sets containing the two elements.
     *
     * @return {@code true} if two separate sets were merged
     * @throws IndexOutOfBoundsException if either element is outside {@code [0, size)}
     */
    public boolean union(int first, int second)
    {
        int firstRoot = find(first);
        int secondRoot = find(second);

        if (firstRoot == secondRoot)
        {
            return false;
        }

        // hanging the shorter tree off the taller keeps the height down
        if (rank[firstRoot] < rank[secondRoot])
        {
            parent[firstRoot] = secondRoot;
        }
        else if (rank[firstRoot] > rank[secondRoot])
        {
            parent[secondRoot] = firstRoot;
        }
        else
        {
            parent[secondRoot] = firstRoot;
            rank[firstRoot]++;
        }

        return true;
    }

    /**
     * Returns whether both elements are in the same set.
     *
     * @throws IndexOutOfBoundsException if either element is outside this set
     */
    public boolean areJoined(int first, int second)
    {
        return find(first) == find(second);
    }

    /**
     * Returns the representative of the element's set.
     *
     * @throws IndexOutOfBoundsException if {@code element} is outside this set
     */
    public int find(int element)
    {
        if (element < 0 || element >= parent.length)
        {
            throw new IndexOutOfBoundsException("Element out of range: " + element);
        }

        int root = element;
        while (parent[root] != root)
        {
            root = parent[root];
        }

        // path compression: point everything on the way at the root
        int step = element;
        while (parent[step] != root)
        {
            int next = parent[step];
            parent[step] = root;
            step = next;
        }

        return root;
    }
}
