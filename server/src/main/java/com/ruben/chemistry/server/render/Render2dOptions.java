package com.ruben.chemistry.server.render;

import com.ruben.chemistry.server.options.OptionSchema;

/**
 * Client options for a render; a {@code null} component means "use the default".
 *
 * @param style {@code text}, {@code circles} or {@code skeletal}
 * @param layout {@code row}, {@code column}, {@code row:<n>} or {@code column:<n>}
 * @param hydrogens {@code separate}, {@code condensed} or {@code none}; ignored by {@code skeletal}
 * @param fragmentGap in pixels
 * @param fontSize symbol height in pixels
 */
public record Render2dOptions(
        String style,
        String layout,
        String hydrogens,
        Double fragmentGap,
        Boolean isotopes,
        Boolean charges,
        Double fontSize,
        Boolean bondGradient,
        Boolean depthBonds)
{
    public static Render2dOptions defaults()
    {
        return new Render2dOptions(null, null, null, null, null, null, null, null, null);
    }
}
