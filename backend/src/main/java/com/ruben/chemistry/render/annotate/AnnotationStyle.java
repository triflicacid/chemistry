package com.ruben.chemistry.render.annotate;

import com.ruben.chemistry.render.Colour;

import java.util.Objects;

/**
 * How the annotation layer draws halos and badges.
 *
 * @param haloOpacity from 0 to 1
 * @param badgeFontSize in pixels, and positive
 * @param badgeColour the colour of badge text that has none of its own
 * @param badgeOutline drawn around badge text to keep it readable over the structure
 */
public record AnnotationStyle(
    double haloOpacity,
    double badgeFontSize,
    Colour badgeColour,
    Colour badgeOutline,
    String fontFamily)
{
    public AnnotationStyle
    {
        if (!(haloOpacity >= 0 && haloOpacity <= 1))
        {
            throw new IllegalArgumentException("A halo's opacity must be between 0 and 1, but was " + haloOpacity);
        }
        if (!(badgeFontSize > 0))
        {
            throw new IllegalArgumentException("A badge's font size must be positive, but was " + badgeFontSize);
        }
    }

    /** Translucent halos, and small dark badges outlined in white. */
    public static AnnotationStyle defaults()
    {
        return new AnnotationStyle(0.45, 12, Colour.BLACK, Colour.WHITE, "Helvetica, Arial, sans-serif");
    }

    public AnnotationStyle withHaloOpacity(double haloOpacity)
    {
        return new AnnotationStyle(haloOpacity, badgeFontSize, badgeColour, badgeOutline, fontFamily);
    }

    public AnnotationStyle withBadgeFontSize(double badgeFontSize)
    {
        return new AnnotationStyle(haloOpacity, badgeFontSize, badgeColour, badgeOutline, fontFamily);
    }

    public AnnotationStyle withBadgeColour(Colour badgeColour)
    {
        return new AnnotationStyle(haloOpacity, badgeFontSize, badgeColour, badgeOutline, fontFamily);
    }

    public AnnotationStyle withBadgeOutline(Colour badgeOutline)
    {
        return new AnnotationStyle(haloOpacity, badgeFontSize, badgeColour, badgeOutline, fontFamily);
    }

    public AnnotationStyle withFontFamily(String fontFamily)
    {
        return new AnnotationStyle(haloOpacity, badgeFontSize, badgeColour, badgeOutline, fontFamily);
    }
}
