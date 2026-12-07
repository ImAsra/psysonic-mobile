import { describe, expect, it } from 'vitest';
import { utilityItemsOverflow } from './useUtilityOverflowMenu';

describe('utilityItemsOverflow', () => {
  it('desktop: the extras go into the menu below 1140 px docked, 980 px floating', () => {
    expect(utilityItemsOverflow(1139, false, false)).toBe(true);
    expect(utilityItemsOverflow(1140, false, false)).toBe(false);
    expect(utilityItemsOverflow(979, true, false)).toBe(true);
    expect(utilityItemsOverflow(980, true, false)).toBe(false);
  });

  it('touch shell: always in the menu, however wide the bar', () => {
    expect(utilityItemsOverflow(1366, false, true)).toBe(true);
    expect(utilityItemsOverflow(2000, true, true)).toBe(true);
  });
});
