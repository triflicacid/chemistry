package com.ruben.chemistry.render.scene;

import com.ruben.chemistry.render.Colour;
import com.ruben.chemistry.render.Point;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Builds a {@link Scene}. */
public final class SceneBuilder
{
    private final double width;
    private final double height;
    private final List<Attribute> attributes = new ArrayList<>();
    private final List<Gradient> gradients = new ArrayList<>();
    private final List<Element<?>> elements = new ArrayList<>();
    private final Deque<Element.Group> open = new ArrayDeque<>();
    private final Lock lock = new Lock();

    private Colour background;
    private int gradientCount;

    /** Starts a scene of this size in pixels. */
    public SceneBuilder(double width, double height)
    {
        this.width = width;
        this.height = height;
    }

    /**
     * Sets a property of the scene as a whole.
     *
     * @param value {@code null} leaves it out
     */
    public SceneBuilder attribute(String name, String value)
    {
        if (value != null)
        {
            attributes.add(Attribute.of(name, value));
        }
        return this;
    }

    /** Fills the whole scene, behind everything else. */
    public SceneBuilder background(Colour colour)
    {
        this.background = colour;
        return this;
    }

    /** Names the scene or the open group, for a reader that cannot see it. */
    public Element.Title title(String text)
    {
        return add(new Element.Title(lock, text));
    }

    /** Describes the scene or the open group at more length, for a reader that cannot see it. */
    public Element.Description description(String text)
    {
        return add(new Element.Description(lock, text));
    }

    public Element.Line line(Point from, Point to)
    {
        return add(new Element.Line(lock, from, to));
    }

    public Element.Circle circle(Point centre, double radius)
    {
        return add(new Element.Circle(lock, centre, radius));
    }

    /** Adds a rectangle from the corner with the smallest coordinates, which is the top left on the page. */
    public Element.Rect rect(Point corner, double width, double height)
    {
        return add(new Element.Rect(lock, corner, width, height));
    }

    /**
     * Adds a polygon through the points in order.
     *
     * @throws IllegalArgumentException if there are fewer than three
     */
    public Element.Polygon polygon(List<Point> points)
    {
        return add(new Element.Polygon(lock, points));
    }

    /** Adds text with nothing written in it yet. */
    public Element.Text text(Point at)
    {
        return add(new Element.Text(lock, at));
    }

    /** Opens a group, which holds everything added until it is {@linkplain #close() closed}. */
    public Element.Group group()
    {
        Element.Group group = add(new Element.Group(lock));
        open.push(group);
        return group;
    }

    /**
     * Closes the group most recently opened.
     *
     * @throws IllegalStateException if no group is open
     */
    public SceneBuilder close()
    {
        if (open.isEmpty())
        {
            throw new IllegalStateException("There is no open group to close");
        }
        open.pop();
        return this;
    }

    /**
     * Defines a gradient along a line.
     *
     * @param idPrefix what the gradient's name starts with
     * @return a paint that refers to the gradient, for {@link Element#fill(String)} or {@link Element#stroke(String)}
     * @throws IllegalArgumentException if there are fewer than two stops
     */
    public String linearGradient(String idPrefix, Point from, Point to, List<Gradient.Stop> stops)
    {
        String id = idPrefix + gradientCount;
        gradients.add(new Gradient(id, from, to, stops));
        gradientCount++;
        return "url(#" + id + ")";
    }

    /** Finishes the scene, closing any open group, after which its elements can no longer change. */
    public Scene build()
    {
        lock.build();
        return new Scene(width, height, background, attributes, gradients, elements);
    }

    private <E extends Element<?>> E add(E element)
    {
        lock.requireOpen();
        if (open.isEmpty())
        {
            elements.add(element);
        }
        else
        {
            open.peek().add(element);
        }
        return element;
    }

    /** Tells every element of a scene whether it has been built, after which it can not change. */
    static final class Lock
    {
        private boolean built;

        boolean isBuilt()
        {
            return built;
        }

        void build()
        {
            built = true;
        }

        void requireOpen()
        {
            if (built)
            {
                throw new IllegalStateException("The scene has been built, so nothing can be added");
            }
        }
    }
}
