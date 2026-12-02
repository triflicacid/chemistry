package com.ruben.chemistry.render.scene;

import com.ruben.chemistry.render.Colour;
import com.ruben.chemistry.render.annotate.AtomLook;
import com.ruben.chemistry.render.annotate.BondLook;

/** Applies {@link AtomLook}s and {@link BondLook}s to what is drawn. */
public final class Looks
{
    /** The weights of red, green and blue in how bright a colour looks. */
    private static final double RED_WEIGHT = 0.2126;
    private static final double GREEN_WEIGHT = 0.7152;
    private static final double BLUE_WEIGHT = 0.0722;

    private Looks()
    {
    }

    /** The look's fill colour, desaturated as the look asks. */
    public static Colour fill(AtomLook look, Colour natural)
    {
        return saturate(look.fill().orElse(natural), look.saturation().orElse(1));
    }

    /** The look's outline colour, desaturated as the look asks. */
    public static Colour outline(AtomLook look, Colour natural)
    {
        return saturate(look.outline().orElse(natural), look.saturation().orElse(1));
    }

    public static Colour stroke(BondLook look, Colour natural)
    {
        return look.colour().orElse(natural);
    }

    /** Applies the look's opacity to the element, if it has one. */
    public static <E extends Element<E>> E apply(E element, AtomLook look)
    {
        look.opacity().ifPresent(element::opacity);
        return element;
    }

    /** Applies the look's opacity to the element, if it has one. */
    public static <E extends Element<E>> E apply(E element, BondLook look)
    {
        look.opacity().ifPresent(element::opacity);
        return element;
    }

    /**
     * The colour moved towards its grey equivalent.
     *
     * @param saturation 0 for the grey equivalent, 1 for unchanged
     */
    static Colour saturate(Colour colour, double saturation)
    {
        if (saturation >= 1)
        {
            return colour;
        }
        int level = (int) Math.round(RED_WEIGHT * colour.red() + GREEN_WEIGHT * colour.green() + BLUE_WEIGHT * colour.blue());
        return colour.mix(new Colour(level, level, level), 1 - saturation);
    }
}
