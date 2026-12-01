/** The side of each HUD dial's square, in CSS pixels. */
export const HUD_SIZE = 110;

/** Distance of the dials from the canvas's edges, in CSS pixels. */
export const HUD_MARGIN = 24;

/** Gap between neighbouring dials, in CSS pixels. */
export const HUD_GAP = 8;

/** Distance of the axes triad's middle, which the roll ring circles, from the canvas's left and bottom edges. */
export const HUD_CENTRE = HUD_MARGIN + HUD_SIZE / 2;

/** The radius of the orbit sphere, in CSS pixels. */
export const SPHERE_RADIUS = 34;

/** Half the side of the fly stick's square track, in CSS pixels; small enough for the lift ring to clear it. */
export const FLY_TRACK = 30;

/** The radius of the fly stick's ball, in CSS pixels. */
export const BALL_RADIUS = 12;

/** Maximum ball offset from the centre along either axis, keeping it inside its track. */
export const BALL_TRAVEL = FLY_TRACK - BALL_RADIUS;

/** Distance of the fly stick's arrowheads from its centre, in CSS pixels. */
export const FLY_ARROW_AT = FLY_TRACK + 9;

/** The radius of the lift ring round the fly stick, in CSS pixels; as wide as the dial's square allows. */
export const LIFT_RING = 48;

/** Ring turn from the top, in radians, for full speed up or down. */
export const LIFT_RANGE = Math.PI / 3;

/** Angle of the up and down marks each side of the ring's top, in radians. */
export const LIFT_MARK_AT = Math.PI / 6;

/** Distance of a sphere's arrowheads from its centre, in CSS pixels. */
export const ARROW_AT = SPHERE_RADIUS + 13;

/** How far from an arrowhead's middle a press still grabs it, in CSS pixels. */
export const ARROW_REACH = 11;
