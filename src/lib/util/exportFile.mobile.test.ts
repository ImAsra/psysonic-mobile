import { beforeEach, describe, expect, it, vi } from 'vitest';

const save = vi.hoisted(() => vi.fn());
const remove = vi.hoisted(() => vi.fn(() => Promise.resolve()));
vi.mock('@tauri-apps/plugin-dialog', () => ({ save }));
vi.mock('@tauri-apps/plugin-fs', () => ({ remove }));
vi.mock('@tauri-apps/api/path', () => ({
  documentDir: async () => '/var/mobile/Containers/Data/Application/APP/Documents',
  join: async (...parts: string[]) => parts.join('/'),
}));

import { offerExportFile, pickExportPath } from '@/lib/util/exportFile';

describe('exports in the touch shell (iOS)', () => {
  beforeEach(() => { save.mockReset(); remove.mockClear(); });

  it('writes into the app\'s own Documents folder first, without asking', async () => {
    await expect(pickExportPath({ defaultPath: 'psysonic-logs.log' }))
      .resolves.toBe('/var/mobile/Containers/Data/Application/APP/Documents/psysonic-logs.log');
    expect(save).not.toHaveBeenCalled();
  });

  it('then hands the written file to the Files picker by its name', async () => {
    save.mockResolvedValue('file:///private/var/mobile/Downloads/psysonic-logs.log');
    await expect(offerExportFile('/var/mobile/Containers/Data/Application/APP/Documents/psysonic-logs.log'))
      .resolves.toBe(true);
    expect(save).toHaveBeenCalledWith({ defaultPath: 'psysonic-logs.log' });
    expect(remove).not.toHaveBeenCalled();
  });

  it('keeps going when the picker fails or is cancelled, and says nothing was exported', async () => {
    save.mockRejectedValue(new Error('cancelled'));
    await expect(offerExportFile('/x/Documents/a.log')).resolves.toBe(false);
  });

  it('removes a backup from Documents once the picker has its copy', async () => {
    save.mockResolvedValue('file:///private/var/mobile/Downloads/a.psyfull');
    await offerExportFile('/x/Documents/a.psyfull', { removeAfter: true });
    expect(remove).toHaveBeenCalledWith('/x/Documents/a.psyfull');
  });

  it('removes a backup also when the picker is cancelled', async () => {
    save.mockResolvedValue(null);
    await expect(offerExportFile('/x/Documents/a.psyfull', { removeAfter: true })).resolves.toBe(false);
    expect(remove).toHaveBeenCalledWith('/x/Documents/a.psyfull');
  });
});
