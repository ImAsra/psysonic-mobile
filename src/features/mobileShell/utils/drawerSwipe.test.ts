import { describe, expect, it } from 'vitest';
import {
  DRAWER_DISMISS_DRAG_PX,
  DRAWER_DISMISS_FLICK_MIN_PX,
  DRAWER_DISMISS_FLICK_SPEED,
  DRAWER_DRAG_START_PX,
  drawerDragStarts,
  drawerSwipeCloses,
} from './drawerSwipe';

describe('drawerSwipeCloses', () => {
  it('a slow pull closes only past the line', () => {
    expect(drawerSwipeCloses(DRAWER_DISMISS_DRAG_PX, 0)).toBe(false);
    expect(drawerSwipeCloses(DRAWER_DISMISS_DRAG_PX + 1, 0)).toBe(true);
  });

  it('a fast flick closes from a shorter pull', () => {
    expect(drawerSwipeCloses(40, DRAWER_DISMISS_FLICK_SPEED + 0.1)).toBe(true);
    expect(drawerSwipeCloses(40, DRAWER_DISMISS_FLICK_SPEED)).toBe(false);
  });

  it('a flick that barely moved is a tap, not a close', () => {
    expect(drawerSwipeCloses(DRAWER_DISMISS_FLICK_MIN_PX, 2)).toBe(false);
  });
});

describe('drawerDragStarts', () => {
  it('starts for a pull to the right', () => {
    expect(drawerDragStarts(DRAWER_DRAG_START_PX + 1, 0)).toBe(true);
  });

  it('leaves small moves, moves to the left and vertical scrolling to the queue', () => {
    expect(drawerDragStarts(DRAWER_DRAG_START_PX, 0)).toBe(false);
    expect(drawerDragStarts(-30, 0)).toBe(false);
    expect(drawerDragStarts(20, 30)).toBe(false);
    expect(drawerDragStarts(20, -30)).toBe(false);
  });
});
