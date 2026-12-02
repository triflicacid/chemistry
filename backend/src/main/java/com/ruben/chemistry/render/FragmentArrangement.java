
package com.ruben.chemistry.render;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** How disconnected fragments are arranged on the page. */
public sealed interface FragmentArrangement
{
    /** Every fragment on one row. */
    Linear ROW = new Linear(false, 0);

    /** Reads {@code row}, {@code column}, {@code row:<n>}, {@code column:<n>} or {@code grid:<template>}. */
    static FragmentArrangement parse(String text)
    {
        String value = text.strip();

        if (value.regionMatches(true, 0, "grid:", 0, 5))
        {
            return parseGrid(value.substring(5).toLowerCase(Locale.ROOT));
        }

        return parseLinear(value);
    }

    /** Reads a row or column arrangement. */
    static Linear parseLinear(String text)
    {
        Matcher line = Pattern.compile("(row|column)(?::(\\d+))?")
                .matcher(text.strip().toLowerCase(Locale.ROOT));

        if (!line.matches())
        {
            throw new IllegalArgumentException("'" + text + "' is not row, column, row:<n>, column:<n> or grid:<template>");
        }

        int perLine = 0;
        if (line.group(2) != null)
        {
            perLine = Integer.parseInt(line.group(2));
            if (perLine < 1)
            {
                throw new IllegalArgumentException("'" + text + "' must allow at least one fragment per line");
            }
        }

        return new Linear(line.group(1).equals("column"), perLine);
    }

    /**
     * Reads a grid template of space-separated cells in rows split by {@code /}.
     * <p>
     * A run of {@code x} holds a fragment and a run of {@code .} reserves space, each sized by its length.
     */
    private static Grid parseGrid(String template)
    {
        List<List<GridPosition>> rows = new ArrayList<>();

        for (String row : template.split("/", -1))
        {
            if (row.isBlank())
            {
                throw new IllegalArgumentException("A grid cannot have an empty row: '" + template + "'");
            }

            List<GridPosition> positions = new ArrayList<>();
            for (String token : row.strip().split("\\s+"))
            {
                if (!token.matches("x+|\\.+"))
                {
                    throw new IllegalArgumentException("'" + token + "' is not a run of x or . in a grid");
                }

                positions.add(new GridPosition(
                        token.length(),
                        token.charAt(0) == 'x'));
            }

            rows.add(positions);
        }

        // the last row repeats for leftover fragments
        if (rows.getLast().stream().noneMatch(GridPosition::occupied))
        {
            throw new IllegalArgumentException("The last row of a grid must hold an x, since it repeats for any fragments left over");
        }

        return new Grid(rows);
    }

    /** Fragments left where the depiction puts them. */
    record AsPlaced() implements FragmentArrangement
    {
    }

    /** A fragment's position and size in a regular grid. */
    record Position(int row, int column, int rowSpan, int columnSpan)
    {
    }

    /**
     * Fragments arranged along rows or columns.
     *
     * @param vertical whether fragments fill each column before the next, rather than each row
     * @param perLine fragments per row or column, {@code 0} for no limit
     */
    record Linear(boolean vertical, int perLine) implements FragmentArrangement
    {
        public Linear
        {
            if (perLine < 0)
            {
                throw new IllegalArgumentException("A line cannot hold " + perLine + " fragments");
            }
        }

        /** Where the fragment at this index sits. */
        public Position positionOf(int index)
        {
            int along = perLine == 0 ? index : index % perLine;
            int across = perLine == 0 ? 0 : index / perLine;

            return vertical
                    ? new Position(along, across, 1, 1)
                    : new Position(across, along, 1, 1);
        }
    }

    /**
     * A position in a grid template.
     *
     * @param width its share of the row
     * @param occupied whether a fragment is placed here
     */
    record GridPosition(int width, boolean occupied)
    {
    }

    /**
     * A fragment's allocated space in a grid.
     *
     * @param column its position within the row
     * @param columnSpan how many positions the row contains
     * @param before the combined width of the preceding positions
     * @param total the combined width of the row
     */
    record GridSlot(int row, int column, int columnSpan, int before, int width, int total)
    {
    }

    /**
     * Fragments arranged in rows of variable-width positions, with the last row repeating for leftovers.
     *
     * @param rows the grid template
     */
    record Grid(List<List<GridPosition>> rows) implements FragmentArrangement
    {
        public Grid
        {
            rows = rows.stream().map(List::copyOf).toList();
        }

        /** The space allocated to the fragment at this index. */
        public GridSlot slotOf(int index)
        {
            int remaining = index;

            // find the template row containing this fragment
            for (int row = 0; row < rows.size(); row++)
            {
                int occupied = (int) rows.get(row).stream()
                        .filter(GridPosition::occupied)
                        .count();

                if (remaining < occupied)
                {
                    return slotIn(row, remaining);
                }

                remaining -= occupied;
            }

            // repeat the final row until every fragment has a position
            int perRow = (int) rows.getLast().stream()
                    .filter(GridPosition::occupied)
                    .count();

            return slotIn(
                    rows.size() - 1,
                    remaining % perRow,
                    rows.size() + remaining / perRow);
        }

        private GridSlot slotIn(int template, int nth)
        {
            return slotIn(template, nth, template);
        }

        /**
         * The space of the nth occupied position, counted from zero, in a template row.
         *
         * @param row the actual row the fragment occupies
         */
        private GridSlot slotIn(int template, int nth, int row)
        {
            List<GridPosition> positions = rows.get(template);
            int total = positions.stream().mapToInt(GridPosition::width).sum();
            int before = 0;

            for (int column = 0; column < positions.size(); column++)
            {
                GridPosition position = positions.get(column);

                if (position.occupied() && nth-- == 0)
                {
                    return new GridSlot(
                            row,
                            column,
                            positions.size(),
                            before,
                            position.width(),
                            total);
                }

                // empty positions still add to the row width
                before += position.width();
            }

            throw new IllegalStateException("No occupied position " + nth + " in template row " + template);
        }
    }
}
