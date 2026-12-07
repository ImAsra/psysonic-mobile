// Route data only: the nav items (navItems.ts) carry icon components, and this module sits in
// the touch shell's chunk, which other chunks import in a cycle (see sidebarRoutes.test.ts).
import { NAV_ITEM_ROUTES, NOT_IN_TOUCH_SIDEBAR } from '@/config/navRoutes';

/** Fixed entries of the sidebar besides the configurable ones, and the top bar's Orbit room. */
const FIXED_ROOTS = ['/', '/now-playing', '/offline', '/settings', '/orbit'];

const SIDEBAR_ROOTS: ReadonlySet<string> = new Set([
  ...FIXED_ROOTS,
  ...Object.values(NAV_ITEM_ROUTES).filter(route => !NOT_IN_TOUCH_SIDEBAR.has(route)),
]);

/**
 * Whether a page is reached straight from the sidebar layouts' sidebar or top bar (tablets,
 * unfolded foldables). There it is a top level, as on the desktop: no back button, which on
 * the phone leads to the Library tab those layouts do not have.
 */
export function isTouchSidebarRoot(pathname: string): boolean {
  return SIDEBAR_ROOTS.has(pathname);
}
