package com.ruben.chemistry.server.render;

import com.ruben.chemistry.render.scene.Scene;

import java.util.List;

/**
 * A molecule drawn with SMARTS matches highlighted.
 *
 * @param merged one scene with every match, rather than a scene per match
 */
public record Match2dRender(boolean merged, int total, int shown, List<Scene> scenes)
{
}
