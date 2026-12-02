package com.ruben.chemistry.render;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Rendering options for a {@link Depiction}; lengths are in pixels. */
public final class RenderStyle
{
    /** The colours chosen for particular elements, overriding {@link ElementColours}. */
    private final Map<String, Colour> colours;

    private final double bondLength;
    private final double margin;
    private final Colour background;
    private final AtomShape atomShape;
    private final boolean isotopes;
    private final boolean charges;
    private final String fontFamily;
    private final double fontSize;
    private final double superscriptScale;
    private final double labelPadding;
    private final double atomRadius;
    private final double hydrogenRadius;
    private final Colour atomOutline;
    private final double atomOutlineWidth;
    private final Colour bondColour;
    private final boolean bondGradient;
    private final double bondWidth;
    private final double bondGap;
    private final double wedgeWidth;
    private final double hashSpacing;
    private final boolean metadata;
    private final FragmentArrangement fragmentArrangement;
    private final double fragmentGap;
    private final CellAlignment gridAlignment;
    private final boolean debugLayout;

    private RenderStyle(Builder builder)
    {
        this.metadata = builder.metadata;
        this.colours = Map.copyOf(builder.colours);
        this.bondLength = builder.bondLength;
        this.margin = builder.margin;
        this.background = builder.background;
        this.atomShape = builder.atomShape;
        this.isotopes = builder.isotopes;
        this.charges = builder.charges;
        this.fontFamily = builder.fontFamily;
        this.fontSize = builder.fontSize;
        this.superscriptScale = builder.superscriptScale;
        this.labelPadding = builder.labelPadding;
        this.atomRadius = builder.atomRadius;
        this.hydrogenRadius = builder.hydrogenRadius;
        this.atomOutline = builder.atomOutline;
        this.atomOutlineWidth = builder.atomOutlineWidth;
        this.bondColour = builder.bondColour;
        this.bondGradient = builder.bondGradient;
        this.bondWidth = builder.bondWidth;
        this.bondGap = builder.bondGap;
        this.wedgeWidth = builder.wedgeWidth;
        this.hashSpacing = builder.hashSpacing;
        this.fragmentArrangement = builder.fragmentArrangement;
        this.fragmentGap = builder.fragmentGap;
        this.gridAlignment = builder.gridAlignment;
        this.debugLayout = builder.debugLayout;
    }

    public static RenderStyle defaults()
    {
        return builder().build();
    }

    public static Builder builder()
    {
        return new Builder();
    }

    /** A builder holding this style's settings. */
    public Builder toBuilder()
    {
        Builder builder = new Builder()
            .bondLength(bondLength)
            .margin(margin)
            .background(background)
            .atomShape(atomShape)
            .isotopes(isotopes)
            .charges(charges)
            .fontFamily(fontFamily)
            .fontSize(fontSize)
            .superscriptScale(superscriptScale)
            .labelPadding(labelPadding)
            .atomRadius(atomRadius)
            .hydrogenRadius(hydrogenRadius)
            .atomOutline(atomOutline)
            .atomOutlineWidth(atomOutlineWidth)
            .bondColour(bondColour)
            .bondGradient(bondGradient)
            .bondWidth(bondWidth)
            .bondGap(bondGap)
            .wedgeWidth(wedgeWidth)
            .hashSpacing(hashSpacing)
            .metadata(metadata)
            .fragmentArrangement(fragmentArrangement)
            .fragmentGap(fragmentGap)
            .gridAlignment(gridAlignment)
            .debugLayout(debugLayout);
        colours.forEach(builder::colour);
        return builder;
    }

    /** The colour an element is drawn in. */
    public Colour colourOf(String element)
    {
        Colour chosen = colours.get(element);
        return chosen != null ? chosen : ElementColours.of(element);
    }

    /** The radius of the circle an element is drawn as, smaller for hydrogen. */
    public double radiusOf(String element)
    {
        return element.equals("H") ? hydrogenRadius : atomRadius;
    }

    /** The pixels in one bond, which scales the whole drawing. */
    public double bondLength()
    {
        return bondLength;
    }

    public double margin()
    {
        return margin;
    }

    /** The colour behind the drawing, or empty for transparent. */
    public Optional<Colour> background()
    {
        return Optional.ofNullable(background);
    }

    public AtomShape atomShape()
    {
        return atomShape;
    }

    /** Whether a mass number is written, which a {@link AtomShape#CIRCLE} never does. */
    public boolean isotopes()
    {
        return isotopes && atomShape == AtomShape.TEXT;
    }

    /** Whether a charge is written, which a {@link AtomShape#CIRCLE} never does. */
    public boolean charges()
    {
        return charges && atomShape == AtomShape.TEXT;
    }

    public String fontFamily()
    {
        return fontFamily;
    }

    public double fontSize()
    {
        return fontSize;
    }

    /** The fraction of {@link #fontSize()} a superscript is written at. */
    public double superscriptScale()
    {
        return superscriptScale;
    }

    /** The clear space a bond leaves around a written symbol. */
    public double labelPadding()
    {
        return labelPadding;
    }

    public double atomRadius()
    {
        return atomRadius;
    }

    public double hydrogenRadius()
    {
        return hydrogenRadius;
    }

    /** The atom outline colour, which keeps a white hydrogen visible. */
    public Colour atomOutline()
    {
        return atomOutline;
    }

    public double atomOutlineWidth()
    {
        return atomOutlineWidth;
    }

    public Colour bondColour()
    {
        return bondColour;
    }

    /** Whether a bond runs between its end atoms' colours rather than {@link #bondColour()}. */
    public boolean bondGradient()
    {
        return bondGradient;
    }

    public double bondWidth()
    {
        return bondWidth;
    }

    /** The distance between the lines of a multiple bond. */
    public double bondGap()
    {
        return bondGap;
    }

    /** The width of the wide end of a wedge or hashed bond. */
    public double wedgeWidth()
    {
        return wedgeWidth;
    }

    public double hashSpacing()
    {
        return hashSpacing;
    }

    /** Whether atoms and bonds are grouped with {@code data-*} attributes tracing them to the molecule, and a click area. */
    public boolean metadata()
    {
        return metadata;
    }

    public FragmentArrangement fragmentArrangement()
    {
        return fragmentArrangement;
    }

    /** The space between one disconnected part and the next, beyond what its atoms need. */
    public double fragmentGap()
    {
        return fragmentGap;
    }

    /** Whether each part's box and grid cell are outlined. */
    public boolean debugLayout()
    {
        return debugLayout;
    }

    /** Where a part sits sideways within its cell or span of cells. */
    public CellAlignment gridAlignment()
    {
        return gridAlignment;
    }

    /** Collects the settings for a {@link RenderStyle}, starting from the defaults. */
    public static final class Builder
    {
        private final Map<String, Colour> colours = new LinkedHashMap<>();

        private double bondLength = 50;
        private double margin = 12;
        private Colour background = Colour.WHITE;
        private AtomShape atomShape = AtomShape.TEXT;
        private boolean isotopes = true;
        private boolean charges = true;
        private String fontFamily = "Helvetica, Arial, sans-serif";
        private double fontSize = 18;
        private double superscriptScale = 0.6;
        private double labelPadding = 3;
        private double atomRadius = 14;
        private double hydrogenRadius = 9;
        private Colour atomOutline = Colour.of("#222222");
        private double atomOutlineWidth = 1;
        private Colour bondColour = Colour.of("#222222");
        private boolean bondGradient = false;
        private double bondWidth = 2;
        private double bondGap = 6;
        private double wedgeWidth = 10;
        private double hashSpacing = 4;
        private boolean metadata = false;
        private FragmentArrangement fragmentArrangement = FragmentArrangement.ROW;
        private double fragmentGap = 30;
        private CellAlignment gridAlignment = CellAlignment.CENTRE;
        private boolean debugLayout = false;

        private Builder()
        {
        }

        public Builder metadata(boolean metadata)
        {
            this.metadata = metadata;
            return this;
        }

        public Builder fragmentArrangement(FragmentArrangement fragmentArrangement)
        {
            this.fragmentArrangement = Objects.requireNonNull(fragmentArrangement, "fragmentArrangement");
            return this;
        }

        public Builder gridAlignment(CellAlignment gridAlignment)
        {
            this.gridAlignment = Objects.requireNonNull(gridAlignment, "gridAlignment");
            return this;
        }

        public Builder debugLayout(boolean debugLayout)
        {
            this.debugLayout = debugLayout;
            return this;
        }

        public Builder fragmentGap(double fragmentGap)
        {
            this.fragmentGap = requireAtLeastZero(fragmentGap, "fragmentGap");
            return this;
        }

        public Builder bondLength(double bondLength)
        {
            this.bondLength = requirePositive(bondLength, "bondLength");
            return this;
        }

        public Builder margin(double margin)
        {
            this.margin = requireAtLeastZero(margin, "margin");
            return this;
        }

        /** Sets the colour behind the drawing, where {@code null} leaves it transparent. */
        public Builder background(Colour background)
        {
            this.background = background;
            return this;
        }

        public Builder atomShape(AtomShape atomShape)
        {
            this.atomShape = Objects.requireNonNull(atomShape, "atomShape");
            return this;
        }

        public Builder isotopes(boolean isotopes)
        {
            this.isotopes = isotopes;
            return this;
        }

        public Builder charges(boolean charges)
        {
            this.charges = charges;
            return this;
        }

        public Builder fontFamily(String fontFamily)
        {
            this.fontFamily = Objects.requireNonNull(fontFamily, "fontFamily");
            return this;
        }

        public Builder fontSize(double fontSize)
        {
            this.fontSize = requirePositive(fontSize, "fontSize");
            return this;
        }

        public Builder superscriptScale(double superscriptScale)
        {
            this.superscriptScale = requirePositive(superscriptScale, "superscriptScale");
            return this;
        }

        public Builder labelPadding(double labelPadding)
        {
            this.labelPadding = requireAtLeastZero(labelPadding, "labelPadding");
            return this;
        }

        public Builder atomRadius(double atomRadius)
        {
            this.atomRadius = requirePositive(atomRadius, "atomRadius");
            return this;
        }

        public Builder hydrogenRadius(double hydrogenRadius)
        {
            this.hydrogenRadius = requirePositive(hydrogenRadius, "hydrogenRadius");
            return this;
        }

        public Builder atomOutline(Colour atomOutline)
        {
            this.atomOutline = Objects.requireNonNull(atomOutline, "atomOutline");
            return this;
        }

        public Builder atomOutlineWidth(double atomOutlineWidth)
        {
            this.atomOutlineWidth = requireAtLeastZero(atomOutlineWidth, "atomOutlineWidth");
            return this;
        }

        public Builder bondColour(Colour bondColour)
        {
            this.bondColour = Objects.requireNonNull(bondColour, "bondColour");
            return this;
        }

        /** Sets whether a bond holds each end atom's colour before blending quickly across its middle. */
        public Builder bondGradient(boolean bondGradient)
        {
            this.bondGradient = bondGradient;
            return this;
        }

        public Builder bondWidth(double bondWidth)
        {
            this.bondWidth = requirePositive(bondWidth, "bondWidth");
            return this;
        }

        public Builder bondGap(double bondGap)
        {
            this.bondGap = requirePositive(bondGap, "bondGap");
            return this;
        }

        public Builder wedgeWidth(double wedgeWidth)
        {
            this.wedgeWidth = requirePositive(wedgeWidth, "wedgeWidth");
            return this;
        }

        public Builder hashSpacing(double hashSpacing)
        {
            this.hashSpacing = requirePositive(hashSpacing, "hashSpacing");
            return this;
        }

        /** Overrides the colour one element is drawn in. */
        public Builder colour(String element, Colour colour)
        {
            colours.put(
                Objects.requireNonNull(element, "element"),
                Objects.requireNonNull(colour, "colour"));
            return this;
        }

        /** Replaces all element colour overrides. */
        public Builder colours(Map<String, Colour> colours)
        {
            this.colours.clear();
            this.colours.putAll(colours);
            return this;
        }

        public RenderStyle build()
        {
            return new RenderStyle(this);
        }

        /** Checks a measurement is finite and above zero. */
        private static double requirePositive(double value, String name)
        {
            if (!(value > 0) || !Double.isFinite(value))
            {
                throw new IllegalArgumentException(name + " must be above zero, but was " + value);
            }
            return value;
        }

        /** Checks a measurement is finite and not below zero. */
        private static double requireAtLeastZero(double value, String name)
        {
            if (!(value >= 0) || !Double.isFinite(value))
            {
                throw new IllegalArgumentException(name + " cannot be below zero, but was " + value);
            }
            return value;
        }
    }
}
