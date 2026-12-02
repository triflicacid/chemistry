package com.ruben.chemistry.notation;

import java.util.ArrayList;
import java.util.List;

/**
 * Thrown when a chemical notation string cannot be parsed.
 *
 * <p>Carries the source text, the failing offset and any enclosing-context frames:
 *
 * <pre>
 * Unexpected atom 'Hg' at line 1, column 10
 * c1ccccc1[Hg]
 *          ^
 *   inside aromatic ring opened at line 1, column 1
 * c1ccccc[Hg]
 * ^
 * </pre>
 */
public class InvalidNotationException extends RuntimeException
{
    /**
     * An enclosing context the parser was inside when it failed.
     *
     * @param description e.g. "inside branch opened at ..."
     * @param position 0-based offset into the exception's {@link #source()} where the context began
     * @param endPosition 0-based offset just past the last character the context spans
     */
    public record ContextFrame(String description, int position, int endPosition)
    {
        /** Creates a frame spanning a single character at {@code position}. */
        public ContextFrame(String description, int position)
        {
            this(description, position, position + 1);
        }
    }

    private final String source;
    private final int position;
    private final String rawMessage;
    private final List<ContextFrame> contextFrames;

    /**
     * Creates an exception for a failure at a single position.
     *
     * @param position 0-based offset into {@code source} where the failure occurred
     */
    public InvalidNotationException(String message, String source, int position)
    {
        this(message, source, position, List.of(), null);
    }

    /**
     * Creates an exception for a failure at a single position, with a cause.
     *
     * @param position 0-based offset into {@code source} where the failure occurred
     */
    public InvalidNotationException(String message, String source, int position, Throwable cause)
    {
        this(message, source, position, List.of(), cause);
    }

    /**
     * Creates an exception for a failure with enclosing-context frames.
     *
     * @param position 0-based offset into {@code source} where the failure occurred
     * @param contextFrames enclosing-context frames, innermost first
     */
    public InvalidNotationException(
        String message,
        String source,
        int position,
        List<ContextFrame> contextFrames)
    {
        this(message, source, position, contextFrames, null);
    }

    /**
     * Creates an exception for a failure with enclosing-context frames, with a cause.
     *
     * @param position 0-based offset into {@code source} where the failure occurred
     * @param contextFrames enclosing-context frames, innermost first
     */
    public InvalidNotationException(
        String message,
        String source,
        int position,
        List<ContextFrame> contextFrames,
        Throwable cause)
    {
        super(render(message, source, position, contextFrames), cause);
        this.rawMessage = message;
        this.source = source;
        this.position = clamp(position, source);
        this.contextFrames = List.copyOf(contextFrames);
    }

    /** Returns a copy with one more context frame appended. */
    public InvalidNotationException withContext(ContextFrame frame)
    {
        List<ContextFrame> enriched = new ArrayList<>(contextFrames);
        enriched.add(frame);
        return new InvalidNotationException(rawMessage, source, position, enriched, getCause());
    }

    public String source()
    {
        return source;
    }

    /** Returns the 0-based offset into {@link #source()} where parsing failed. */
    public int position()
    {
        return position;
    }

    /** Returns the 1-based line of {@link #position()}. */
    public int line()
    {
        return lineOf(source, position);
    }

    /** Returns the 1-based column of {@link #position()}. */
    public int column()
    {
        return columnOf(source, position);
    }

    /** Returns the message without position decoration or context frames. */
    public String rawMessage()
    {
        return rawMessage;
    }

    public List<ContextFrame> contextFrames()
    {
        return contextFrames;
    }

    /** Clamps a position to {@code [0, source.length()]}. */
    private static int clamp(int position, String source)
    {
        return Math.clamp(position, 0, source.length());
    }

    /** Renders the message with its position, followed by one block per context frame. */
    private static String render(
        String message,
        String source,
        int position,
        List<ContextFrame> contextFrames)
    {
        int clamped = clamp(position, source);
        StringBuilder sb = new StringBuilder();
        sb.append(message)
            .append(" at line ").append(lineOf(source, clamped))
            .append(", column ").append(columnOf(source, clamped))
            .append(System.lineSeparator())
            .append(pointerBlock(source, clamped));

        for (ContextFrame frame : contextFrames)
        {
            int framePos = clamp(frame.position(), source);
            int frameEnd = clamp(frame.endPosition(), source);
            sb.append(System.lineSeparator())
                .append("  ").append(frame.description())
                .append(" at line ").append(lineOf(source, framePos))
                .append(", column ").append(columnOf(source, framePos))
                .append(System.lineSeparator())
                .append(pointerBlock(source, framePos, frameEnd));
        }

        return sb.toString();
    }

    private static int lineOf(String source, int position)
    {
        int line = 1;
        for (int i = 0; i < position && i < source.length(); i++)
        {
            if (source.charAt(i) == '\n')
            {
                line++;
            }
        }
        return line;
    }

    private static int columnOf(String source, int position)
    {
        int lineStart = lineStart(source, position);
        return position - lineStart + 1;
    }

    private static int lineStart(String source, int position)
    {
        // searching from the previous character keeps a position on a newline in the line it ends
        int searchFrom = Math.max(0, Math.min(position, source.length()) - 1);
        int newline = source.lastIndexOf('\n', searchFrom);
        return newline + 1;
    }

    /** Returns the source line containing the position, followed by a caret marking it. */
    private static String pointerBlock(String source, int position)
    {
        return pointerBlock(source, position, position + 1);
    }

    /**
     * Returns the source line with markers over the range.
     *
     * @param position 0-based start offset, inclusive
     * @param endPosition 0-based end offset, exclusive
     */
    private static String pointerBlock(String source, int position, int endPosition)
    {
        int lineStart = lineStart(source, position);
        int lineEnd = source.indexOf('\n', position);
        if (lineEnd == -1)
        {
            lineEnd = source.length();
        }
        String line = source.substring(lineStart, lineEnd);
        int column = position - lineStart;
        int spanLength = Math.max(1, Math.min(endPosition, lineEnd) - position);

        StringBuilder marker = new StringBuilder(" ".repeat(Math.max(0, column)));
        marker.append('^');
        marker.repeat("~", spanLength - 1);

        return line + System.lineSeparator() + marker;
    }
}
