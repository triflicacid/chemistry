package com.ruben.chemistry.server.render;

import com.ruben.chemistry.render.Structure2D;
import com.ruben.chemistry.render.MoleculeSnapshot;
import com.ruben.chemistry.render.scene.Scene;

/**
 * One drawing of a molecule, with the layout its SVG indices refer to.
 *
 * @param svg the scene as an SVG document
 */
public record Render2d(Scene scene, String svg, Structure2D layout)
{
    public MoleculeSnapshot snapshot()
    {
        return layout.snapshot();
    }
}
