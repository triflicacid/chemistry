package com.ruben.chemistry.render.annotate;

import com.ruben.chemistry.render.Colour;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * How to restyle one atom.
 *
 * @param opacity from 0 (invisible) to 1
 * @param saturation from 0 (grey) to 1 (unchanged)
 */
public record AtomLook(
    Optional<Colour> fill,
    Optional<Colour> outline,
    OptionalDouble opacity,
    OptionalDouble saturation,
    Optional<Halo> halo,
    Optional<Badge> badge)
{
    /** A look that changes nothing. */
    public static final AtomLook NONE = new AtomLook(Optional.empty(), Optional.empty(), OptionalDouble.empty(), OptionalDouble.empty(), Optional.empty(), Optional.empty());

    public AtomLook
    {
        Utils.requireFraction(opacity, "opacity");
        Utils.requireFraction(saturation, "saturation");
    }

    public AtomLook withFill(Colour fill)
    {
        return new AtomLook(Optional.of(fill), outline, opacity, saturation, halo, badge);
    }

    public AtomLook withOutline(Colour outline)
    {
        return new AtomLook(fill, Optional.of(outline), opacity, saturation, halo, badge);
    }

    public AtomLook withOpacity(double opacity)
    {
        return new AtomLook(fill, outline, OptionalDouble.of(opacity), saturation, halo, badge);
    }

    public AtomLook withSaturation(double saturation)
    {
        return new AtomLook(fill, outline, opacity, OptionalDouble.of(saturation), halo, badge);
    }

    public AtomLook withHalo(Halo halo)
    {
        return new AtomLook(fill, outline, opacity, saturation, Optional.of(halo), badge);
    }

    public AtomLook withBadge(Badge badge)
    {
        return new AtomLook(fill, outline, opacity, saturation, halo, Optional.of(badge));
    }

    /** Takes each aspect from this look where set, and from {@code base} otherwise. */
    public AtomLook over(AtomLook base)
    {
        return new AtomLook(
            fill.or(() -> base.fill),
            outline.or(() -> base.outline),
            Utils.firstPresent(opacity, base.opacity),
            Utils.firstPresent(saturation, base.saturation),
            halo.or(() -> base.halo),
            badge.or(() -> base.badge));
    }
}
