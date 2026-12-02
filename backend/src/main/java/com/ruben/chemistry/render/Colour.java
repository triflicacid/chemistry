package com.ruben.chemistry.render;

/**
 * An RGB colour.
 *
 * @param red 0 to 255
 * @param green 0 to 255
 * @param blue 0 to 255
 */
public record Colour(int red, int green, int blue)
{
    /** The largest value of a channel. */
    private static final int FULL = 255;

    /** Length of a hex colour without its leading hash. */
    private static final int HEX_DIGITS = 6;

    /** Black. */
    public static final Colour BLACK = new Colour(0, 0, 0);

    /** White. */
    public static final Colour WHITE = new Colour(FULL, FULL, FULL);

    public Colour
    {
        requireChannel(red, "red");
        requireChannel(green, "green");
        requireChannel(blue, "blue");
    }

    /** Parses six hex digits, with or without a leading {@code #}. */
    public static Colour of(String hex)
    {
        String digits = hex.startsWith("#") ? hex.substring(1) : hex;
        if (digits.length() != HEX_DIGITS)
        {
            throw new IllegalArgumentException("A hex colour needs " + HEX_DIGITS + " digits, but '" + hex + "' has " + digits.length());
        }

        try
        {
            int packed = Integer.parseInt(digits, 16);
            return new Colour((packed >> 16) & FULL, (packed >> 8) & FULL, packed & FULL);
        }
        catch (NumberFormatException notHex)
        {
            throw new IllegalArgumentException("'" + hex + "' is not a hex colour", notHex);
        }
    }

    /**
     * Mixes this colour with another, channel by channel.
     *
     * @param fraction 0 for all of this colour to 1 for all of the other
     */
    public Colour mix(Colour other, double fraction)
    {
        if (!(fraction >= 0) || !(fraction <= 1))
        {
            throw new IllegalArgumentException("A mix must be between 0 and 1, but was " + fraction);
        }
        return new Colour(
            channelBetween(red, other.red, fraction),
            channelBetween(green, other.green, fraction),
            channelBetween(blue, other.blue, fraction));
    }

    /** This colour as a lower-case {@code #rrggbb} string. */
    public String hex()
    {
        return String.format("#%02x%02x%02x", red, green, blue);
    }

    @Override
    public String toString()
    {
        return hex();
    }

    private static int channelBetween(int from, int to, double fraction)
    {
        return (int) Math.round(from + (to - from) * fraction);
    }

    private static void requireChannel(int value, String name)
    {
        if (value < 0 || value > FULL)
        {
            throw new IllegalArgumentException("A colour's " + name + " must be between 0 and " + FULL + ", but was " + value);
        }
    }
}
