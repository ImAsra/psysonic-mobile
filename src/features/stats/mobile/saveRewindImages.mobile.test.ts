/**
 * Rewind's "save every page": each PNG goes through a cache file into the phone's photos,
 * one page at a time, and a refused permission comes back as its own error.
 */
import { beforeEach, describe, expect, it, vi } from 'vitest';

const mocks = vi.hoisted(() => ({
  invoke: vi.fn(),
  writeFile: vi.fn(async () => {}),
  remove: vi.fn(async () => {}),
  android: vi.fn(),
  platform: { IS_ANDROID: false, IS_IOS: true },
}));

vi.mock('@tauri-apps/api/core', () => ({ invoke: mocks.invoke }));
vi.mock('@tauri-apps/api/path', () => ({
  appCacheDir: async () => '/cache',
  join: async (...parts: string[]) => parts.join('/'),
}));
vi.mock('@tauri-apps/plugin-fs', () => ({ writeFile: mocks.writeFile, remove: mocks.remove }));
vi.mock('@/lib/util/exportFile', () => ({ androidSaveImageToGallery: mocks.android }));
vi.mock('@/lib/util/platform', () => mocks.platform);

import { GalleryPermissionError, saveAllPages, saveImageToPhotos } from './saveRewindImages';

const blob = () => new Blob([new Uint8Array([1, 2, 3])]);

describe('saveImageToPhotos', () => {
  beforeEach(() => {
    Object.values(mocks).forEach(m => typeof m === 'function' && m.mockReset());
    mocks.writeFile.mockResolvedValue(undefined);
    mocks.remove.mockResolvedValue(undefined);
    mocks.platform.IS_ANDROID = false;
    mocks.platform.IS_IOS = true;
  });

  it('iPhone: writes the PNG to the cache, adds it to the photo library and cleans up', async () => {
    mocks.invoke.mockResolvedValue(undefined);
    await saveImageToPhotos(blob(), 'p1.png');
    const path = (mocks.writeFile.mock.calls[0] as unknown[])[0] as string;
    expect(path).toMatch(/^\/cache\/rewind-\d+-p1\.png$/);
    expect(mocks.invoke).toHaveBeenCalledWith('save_image_to_photos', { path });
    expect(mocks.remove).toHaveBeenCalledWith(path);
  });

  it('Android: hands the file to the gallery bridge under its own name', async () => {
    mocks.platform.IS_ANDROID = true;
    mocks.platform.IS_IOS = false;
    mocks.android.mockResolvedValue('content://media/1');
    await saveImageToPhotos(blob(), 'p2.png');
    expect(mocks.android).toHaveBeenCalledWith(expect.stringMatching(/rewind-\d+-p2\.png$/), 'p2.png');
    expect(mocks.invoke).not.toHaveBeenCalled();
  });

  it('turns a refused permission into GalleryPermissionError', async () => {
    mocks.invoke.mockRejectedValue('permission');
    await expect(saveImageToPhotos(blob(), 'p.png')).rejects.toBeInstanceOf(GalleryPermissionError);
    expect(mocks.remove).toHaveBeenCalled();
  });
});

describe('saveAllPages', () => {
  it('renders and saves one page after the other and reports each', async () => {
    mocks.invoke.mockResolvedValue(undefined);
    const order: string[] = [];
    const render = vi.fn(async (page: string, position: number) => {
      order.push(`render ${page}`);
      return { blob: blob(), name: `${position}.png` };
    });
    mocks.invoke.mockImplementation(async () => { order.push('save'); });
    const onSaved = vi.fn();
    await saveAllPages(['a', 'b'], render, onSaved);
    expect(order).toEqual(['render a', 'save', 'render b', 'save']);
    expect(onSaved.mock.calls).toEqual([[1], [2]]);
  });
});
