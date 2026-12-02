package com.ruben.chemistry.render.scene;

import com.ruben.chemistry.render.Colour;

import java.util.List;
import java.util.Optional;

/**
 * A drawing as shapes and text at coordinates in pixels, with the origin at the top left and y pointing down.
 *
 * @param background what fills it behind everything else, if anything does
 * @param elements what is drawn, back to front
 */
public record Scene(
    double width,
    double height,
    Optional<Colour> background,
    List<Attribute> attributes,
    List<Gradient> gradients,
    List<Element<?>> elements)
{
    /** As the canonical constructor, with a {@code null} background meaning nothing fills it. */
    Scene(double width, double height, Colour background, List<Attribute> attributes, List<Gradient> gradients, List<Element<?>> elements)
    {
        this(width, height, Optional.ofNullable(background), attributes, gradients, elements);
    }
}
