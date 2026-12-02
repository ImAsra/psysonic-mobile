import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '@/test/helpers/renderWithProviders';
import { importAnyBackupFromPath, pickBackupImportPath } from '@/features/settings';
import { confirmChoice } from '@/features/settings/utils/confirmChoice';
import { useConfirmModalStore } from '@/store/confirmModalStore';
import { LoginRestoreBackup } from './LoginRestoreBackup';

vi.mock('@/features/settings', () => ({
  pickBackupImportPath: vi.fn(),
  importAnyBackupFromPath: vi.fn(),
}));

vi.mock('@/features/settings/utils/confirmChoice', () => ({
  confirmChoice: vi.fn(),
}));

const actual = await vi.importActual<typeof import('@/features/settings/utils/confirmChoice')>(
  '@/features/settings/utils/confirmChoice',
);

describe('LoginRestoreBackup (touch)', () => {
  beforeEach(() => {
    vi.mocked(pickBackupImportPath).mockResolvedValue('/tmp/backup.psyfull');
    vi.mocked(importAnyBackupFromPath).mockReturnValue(new Promise(() => {}));
    vi.mocked(confirmChoice).mockResolvedValue(true);
    useConfirmModalStore.setState(useConfirmModalStore.getInitialState());
  });

  afterEach(() => {
    vi.restoreAllMocks();
    vi.mocked(pickBackupImportPath).mockReset();
    vi.mocked(importAnyBackupFromPath).mockReset();
    vi.mocked(confirmChoice).mockReset();
  });

  it('asks "another device" and shows the busy overlay while the backup restores', async () => {
    const user = userEvent.setup();
    const view = renderWithProviders(<LoginRestoreBackup hasExistingData={false} />);

    expect(view.getByText('Using Psysonic on another device?')).toBeInTheDocument();
    await user.click(view.getByRole('button', { name: 'Restore from backup' }));

    expect(confirmChoice).not.toHaveBeenCalled();
    expect(importAnyBackupFromPath).toHaveBeenCalledWith('/tmp/backup.psyfull');
    expect(view.getByRole('status')).toBeInTheDocument();
  });

  it('mounts the app dialog itself, since the login renders outside AppShell', async () => {
    vi.mocked(confirmChoice).mockImplementation(actual.confirmChoice);
    const user = userEvent.setup();
    const view = renderWithProviders(<LoginRestoreBackup hasExistingData />);

    await user.click(view.getByRole('button', { name: 'Restore from backup' }));

    expect(await view.findByRole('dialog')).toBeInTheDocument();
  });

  it('uses the app dialog, not window.confirm, before replacing saved servers', async () => {
    const confirm = vi.spyOn(window, 'confirm');
    vi.mocked(confirmChoice).mockResolvedValue(false);
    const user = userEvent.setup();
    const view = renderWithProviders(<LoginRestoreBackup hasExistingData />);

    await user.click(view.getByRole('button', { name: 'Restore from backup' }));

    expect(confirmChoice).toHaveBeenCalledTimes(1);
    expect(confirm).not.toHaveBeenCalled();
    expect(pickBackupImportPath).not.toHaveBeenCalled();
  });
});
