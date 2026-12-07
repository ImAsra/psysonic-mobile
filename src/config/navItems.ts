import React from 'react';
import {
  Disc3, Users, Music4, Radio, Heart, BarChart3,
  HelpCircle, Tags, Smile, ListMusic, Cast, TrendingUp,
  FolderOpen, HardDriveUpload, Wand2, Shuffle, Dices, Sparkles,
  AudioLines, Feather, Gem, Flame, Share2, Disc,
} from 'lucide-react';
import { NAV_ITEM_ROUTES } from './navRoutes';

export interface NavItemMeta {
  icon: React.ElementType;
  labelKey: string;
  defaultLabel?: string;
  to: string;
  section: 'library' | 'system';
}

// All configurable nav items — order and visibility controlled by sidebarStore.
export const ALL_NAV_ITEMS: Record<string, NavItemMeta> = {
  mainstage:    { icon: Disc3,          labelKey: 'sidebar.mainstage',    to: NAV_ITEM_ROUTES.mainstage, section: 'library' },
  newReleases:  { icon: Radio,          labelKey: 'sidebar.newReleases',  to: NAV_ITEM_ROUTES.newReleases, section: 'library' },
  allAlbums:    { icon: Music4,         labelKey: 'sidebar.allAlbums',    to: NAV_ITEM_ROUTES.allAlbums, section: 'library' },
  tracks:       { icon: AudioLines,     labelKey: 'sidebar.tracks',       to: NAV_ITEM_ROUTES.tracks, section: 'library' },
  randomPicker: { icon: Wand2,          labelKey: 'sidebar.randomPicker', to: NAV_ITEM_ROUTES.randomPicker, section: 'library' },
  randomMix:    { icon: Shuffle,        labelKey: 'sidebar.randomMix',    to: NAV_ITEM_ROUTES.randomMix, section: 'library' },
  randomAlbums: { icon: Dices,          labelKey: 'sidebar.randomAlbums', to: NAV_ITEM_ROUTES.randomAlbums, section: 'library' },
  luckyMix:     { icon: Sparkles,       labelKey: 'sidebar.feelingLucky', to: NAV_ITEM_ROUTES.luckyMix, section: 'library' },
  artists:      { icon: Users,          labelKey: 'sidebar.artists',      to: NAV_ITEM_ROUTES.artists, section: 'library' },
  composers:    { icon: Feather,        labelKey: 'sidebar.composers',    to: NAV_ITEM_ROUTES.composers, section: 'library' },
  genres:       { icon: Tags,           labelKey: 'sidebar.genres',       to: NAV_ITEM_ROUTES.genres, section: 'library' },
  moods:        { icon: Smile,          labelKey: 'sidebar.moods',        defaultLabel: 'Moods', to: NAV_ITEM_ROUTES.moods, section: 'library' },
  labels:       { icon: Disc,           labelKey: 'sidebar.labels',       defaultLabel: 'Labels', to: NAV_ITEM_ROUTES.labels, section: 'library' },
  favorites:    { icon: Heart,          labelKey: 'sidebar.favorites',    to: NAV_ITEM_ROUTES.favorites, section: 'library' },
  playlists:    { icon: ListMusic,      labelKey: 'sidebar.playlists',    to: NAV_ITEM_ROUTES.playlists, section: 'library' },
  shared:       { icon: Share2,         labelKey: 'sidebar.shared',       defaultLabel: 'ND Shares', to: NAV_ITEM_ROUTES.shared, section: 'library' },
  mostPlayed:   { icon: TrendingUp,     labelKey: 'sidebar.mostPlayed',   to: NAV_ITEM_ROUTES.mostPlayed, section: 'library' },
  losslessAlbums:{ icon: Gem,           labelKey: 'sidebar.losslessAlbums',to: NAV_ITEM_ROUTES.losslessAlbums, section: 'library' },
  radio:        { icon: Cast,           labelKey: 'sidebar.radio',        to: NAV_ITEM_ROUTES.radio, section: 'library' },
  folderBrowser:{ icon: FolderOpen,     labelKey: 'sidebar.folderBrowser',to: NAV_ITEM_ROUTES.folderBrowser, section: 'library' },
  deviceSync:   { icon: HardDriveUpload,labelKey: 'sidebar.deviceSync',   to: NAV_ITEM_ROUTES.deviceSync, section: 'library' },
  burner:       { icon: Flame,          labelKey: 'sidebar.burner',       to: NAV_ITEM_ROUTES.burner, section: 'library' },
  statistics:   { icon: BarChart3,      labelKey: 'sidebar.statistics',   to: NAV_ITEM_ROUTES.statistics, section: 'system'  },
  help:         { icon: HelpCircle,     labelKey: 'sidebar.help',         to: NAV_ITEM_ROUTES.help, section: 'system'  },
};
