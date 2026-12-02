import { useState } from 'react';
import { createPortal } from 'react-dom';
import { useTranslation } from 'react-i18next';
import type { TFunction } from 'i18next';
import { Download } from 'lucide-react';
import { importAnyBackupFromPath, pickBackupImportPath } from '@/features/settings';
import { confirmChoice } from '@/features/settings/utils/confirmChoice';
import { showToast } from '@/lib/dom/toast';
import { IS_MOBILE_SHELL } from '@/lib/util/platform';
import GlobalConfirmModal from '@/ui/GlobalConfirmModal';

interface Props {
  /** Saved servers exist, so a restore replaces settings the user already has. */
  hasExistingData: boolean;
  disabled?: boolean;
}

/** Touch shell: the app's own dialog, since a WKWebView `confirm()` may answer "no" unasked. */
async function confirmReplace(t: TFunction): Promise<boolean> {
  if (!IS_MOBILE_SHELL) return window.confirm(t('settings.backupImportAnyConfirm'));
  return confirmChoice({
    title: t('login.restoreBackup'),
    message: t('settings.backupImportAnyConfirm'),
    confirmLabel: t('login.restoreBackup'),
    cancelLabel: t('common.cancel'),
  });
}

/**
 * Login → "Restore from backup": brings settings, servers and library databases over
 * from another computer before the first login. The import reloads the window.
 */
export function LoginRestoreBackup({ hasExistingData, disabled }: Props) {
  const { t } = useTranslation();
  const [restoring, setRestoring] = useState(false);

  const handleRestore = async () => {
    if (hasExistingData && !(await confirmReplace(t))) return;
    const path = await pickBackupImportPath();
    if (!path) return;
    setRestoring(true);
    try {
      await importAnyBackupFromPath(path);
    } catch (e) {
      console.error('Import failed', e);
      showToast(t('settings.backupImportError'), 4000, 'error');
      setRestoring(false);
    }
  };

  if (IS_MOBILE_SHELL) {
    // Touch: a quiet text button under "Connect"; a phone backup can take a while,
    // so the import shows the same kind of busy overlay as Settings → Backup.
    // The login route renders outside AppShell, so it mounts the app dialog itself.
    return (
      <div className="login-restore login-restore--touch">
        <GlobalConfirmModal />
        <span className="login-restore__question">{t('login.anotherDevice')}</span>
        <button
          type="button"
          className="login-restore-link"
          onClick={() => { void handleRestore(); }}
          disabled={disabled || restoring}
          aria-busy={restoring}
        >
          <Download size={17} aria-hidden="true" />
          {restoring ? t('login.restoringBackup') : t('login.restoreBackup')}
        </button>
        {restoring && typeof document !== 'undefined' && createPortal(
          <div className="login-restore-overlay" role="status" aria-live="polite">
            <div className="login-restore-overlay__card">
              <div className="spinner" aria-hidden="true" />
              <div className="login-restore-overlay__title">{t('settings.backupOverlayImportTitle')}</div>
              <div className="login-restore-overlay__hint">{t('settings.backupOverlayHint')}</div>
            </div>
          </div>,
          document.body,
        )}
      </div>
    );
  }

  return (
    <div className="login-restore">
      <div className="login-divider"><span>{t('login.anotherComputer')}</span></div>
      <button
        type="button"
        className="btn btn-surface login-restore-btn"
        onClick={() => { void handleRestore(); }}
        disabled={disabled || restoring}
        aria-busy={restoring}
      >
        <Download size={16} aria-hidden="true" />
        {restoring ? t('login.restoringBackup') : t('login.restoreBackup')}
      </button>
    </div>
  );
}
