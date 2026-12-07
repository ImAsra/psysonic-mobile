/** Drag distance (px) to the right past which releasing the drawer closes it. */
export const DRAWER_DISMISS_DRAG_PX = 90;
/** A flick to the right this fast (px/ms) closes the drawer from a shorter drag. */
export const DRAWER_DISMISS_FLICK_SPEED = 0.5;
/** The shortest drag (px) a flick needs, so a tap never closes. */
export const DRAWER_DISMISS_FLICK_MIN_PX = 24;
/** Finger travel (px) before the gesture counts as a drag in one direction. */
export const DRAWER_DRAG_START_PX = 8;

/** Whether a finger that went `dx` px to the right, last at `speed` px/ms, closes the drawer. */
export function drawerSwipeCloses(dx: number, speed: number): boolean {
  if (dx > DRAWER_DISMISS_DRAG_PX) return true;
  return speed > DRAWER_DISMISS_FLICK_SPEED && dx > DRAWER_DISMISS_FLICK_MIN_PX;
}

/**
 * Whether a finger that moved by (`dx`, `dy`) starts dragging the drawer: to the right and
 * more sideways than up or down (a vertical move scrolls the queue).
 */
export function drawerDragStarts(dx: number, dy: number): boolean {
  return dx > DRAWER_DRAG_START_PX && dx > Math.abs(dy);
}
