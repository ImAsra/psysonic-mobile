import { invoke } from '@tauri-apps/api/core';
import { appCacheDir, join } from '@tauri-apps/api/path';
import { remove, writeFile } from '@tauri-apps/plugin-fs';
import { androidSaveImageToGallery } from '@/lib/util/exportFile';
import { IS_ANDROID, IS_IOS } from '@/lib/util/platform';

/** Thrown when the phone has not allowed saving pictures yet (the system just asked). */
export class GalleryPermissionError extends Error {
  constructor() {
    super('permission');
    this.name = 'GalleryPermissionError';
  }
}

const isPermission = (err: unknown) => String(err instanceof Error ? err.message : err).includes('permission');

/**
 * Puts one Rewind page into the phone's photos: Android's gallery (album "Psysonic",
 * `PsysonicFiles.saveImageToGallery`), the iPhone's photo library (`save_image_to_photos`).
 * The PNG goes through a file in the app cache, not through the bridge as bytes.
 */
export async function saveImageToPhotos(blob: Blob, name: string): Promise<void> {
  const path = await join(await appCacheDir(), `rewind-${Date.now()}-${name}`);
  await writeFile(path, new Uint8Array(await blob.arrayBuffer()));
  try {
    if (IS_ANDROID) await androidSaveImageToGallery(path, name);
    else if (IS_IOS) await invoke('save_image_to_photos', { path });
    else throw new Error('unsupported');
  } catch (err) {
    if (isPermission(err)) throw new GalleryPermissionError();
    throw err;
  } finally {
    // Android moved the file already; iOS copied it into the library.
    await remove(path).catch(() => {});
  }
}

/**
 * Renders and saves every page in order, one at a time (each PNG is about 1080×1920:
 * rendering them all first would hold them all in memory). `onSaved` gets the count so far.
 */
export async function saveAllPages<T>(
  pages: T[],
  render: (page: T, position: number) => Promise<{ blob: Blob; name: string }>,
  onSaved: (done: number) => void,
): Promise<void> {
  for (let i = 0; i < pages.length; i++) {
    const { blob, name } = await render(pages[i], i + 1);
    await saveImageToPhotos(blob, name);
    onSaved(i + 1);
  }
}
