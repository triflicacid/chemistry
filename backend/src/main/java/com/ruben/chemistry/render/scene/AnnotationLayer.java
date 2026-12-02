package com.ruben.chemistry.render.scene;

import com.ruben.chemistry.render.Point;
import com.ruben.chemistry.render.annotate.AnnotationStyle;
import com.ruben.chemistry.render.annotate.Badge;
import com.ruben.chemistry.render.annotate.Halo;

/** Draws an {@link AnnotationStyle} onto a scene. */
public final class AnnotationLayer
{
    private final SceneBuilder scene;
    private final AnnotationStyle style;

    public AnnotationLayer(SceneBuilder scene, AnnotationStyle style)
    {
        this.scene = scene;
        this.style = style;
    }

    /**
     * Draws a halo behind an atom.
     *
     * @param radius how far the atom reaches from its centre, which the halo's scale multiplies
     */
    public void atomHalo(Point centre, double radius, Halo halo)
    {
        scene.circle(centre, radius * halo.radiusScale())
            .fill(halo.colour()).opacity(style.haloOpacity());
    }

    /**
     * Draws a halo behind a bond.
     *
     * @param width how thick the bond is, which the halo's scale multiplies
     */
    public void bondHalo(Point from, Point to, double width, Halo halo)
    {
        scene.line(from, to)
            .stroke(halo.colour()).strokeWidth(width * halo.radiusScale()).roundCaps().opacity(style.haloOpacity());
    }

    /** Draws a badge with the middle of its text at a point. */
    public void badge(Point at, Badge badge)
    {
        scene.text(at)
            .attribute("font-family", style.fontFamily())
            .attribute("font-size", style.badgeFontSize())
            .fill(badge.colour().orElse(style.badgeColour()))
            .stroke(style.badgeOutline())
            .strokeWidth(style.badgeFontSize() / 4)
            .attribute("paint-order", "stroke")
            .attribute("text-anchor", "middle")
            .attribute("dominant-baseline", "central")
            .content(badge.text());
    }
}
