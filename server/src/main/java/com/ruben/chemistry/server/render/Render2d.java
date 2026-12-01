package com.ruben.chemistry.server.render;

import com.ruben.chemistry.render.Structure2D;
import com.ruben.chemistry.render.MoleculeSnapshot;
import com.ruben.chemistry.render.scene.Scene;

/**
 * One drawing of a molecule; the layout and its snapshot are what the SVG's indices refer to, and a later render makes new ones.
 *
 * @param svg the scene written as an SVG document
 */
public record Render2d(Scene scene, String svg, Structure2D layout)
{
    /** Returns the snapshot the layout's indices refer to. */
    public MoleculeSnapshot snapshot()
    {
        return layout.snapshot();
    }
}
