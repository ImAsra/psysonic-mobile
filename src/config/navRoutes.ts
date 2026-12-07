/**
 * Routes of the configurable nav items, without their icons and labels (navItems.ts).
 * Plain data with no imports: any bundle chunk can hold it, even one that other chunks
 * import in a cycle.
 */
export const NAV_ITEM_ROUTES = {
  mainstage: '/',
  newReleases: '/new-releases',
  allAlbums: '/albums',
  tracks: '/tracks',
  randomPicker: '/random',
  randomMix: '/random/mix',
  randomAlbums: '/random/albums',
  luckyMix: '/lucky-mix',
  artists: '/artists',
  composers: '/composers',
  genres: '/genres',
  moods: '/moods',
  labels: '/labels',
  favorites: '/favorites',
  playlists: '/playlists',
  shared: '/shared',
  mostPlayed: '/most-played',
  losslessAlbums: '/lossless-albums',
  radio: '/radio',
  folderBrowser: '/folders',
  deviceSync: '/device-sync',
  burner: '/burn',
  statistics: '/statistics',
  help: '/help',
} as const;

/**
 * Routes the touch shell's Library tab leaves out: shown as tabs or in the
 * profile sheet, or desktop-only (USB device sync, CD burning). The touch
 * settings list only the entries that do appear there.
 */
export const NOT_IN_TOUCH_LIBRARY: ReadonlySet<string> = new Set([
  '/', '/playlists', '/statistics', '/help', '/device-sync', '/burn',
]);

/**
 * Routes the touch shell's sidebar (tablets, unfolded foldables) leaves out: the same as the
 * Library tab, except Mainstage and Playlists, the phone's other tabs, which the sidebar
 * replaces there.
 */
export const NOT_IN_TOUCH_SIDEBAR: ReadonlySet<string> = new Set(
  [...NOT_IN_TOUCH_LIBRARY].filter(route => route !== '/' && route !== '/playlists'),
);
