import { useTranslation } from 'react-i18next';
import { useLocation } from 'react-router';
import { ChevronLeft } from 'lucide-react';
import { useMobileBack } from '@/features/mobileShell/hooks/useMobileBack';
import { useShellLayout } from '@/features/mobileShell/hooks/useShellLayout';
import { MOBILE_TAB_LABEL_KEYS } from '@/features/mobileShell/utils/mobileTabs';
import { isTouchSidebarRoot } from '@/features/mobileShell/utils/sidebarRoutes';
import { useMobileActiveTab } from '@/features/mobileShell/hooks/useMobileActiveTab';

/**
 * Glass back button. `pill` shows the parent tab's name ("‹ Library"),
 * `round` is the bare chevron used over detail heroes. The sidebar layouts (tablets) have
 * no tabs: the pill says "Back", and a page the sidebar opens gets none.
 */
export default function MobileBackButton({ variant = 'pill' }: { variant?: 'pill' | 'round' }) {
  const { t } = useTranslation();
  const goBack = useMobileBack();
  const tab = useMobileActiveTab();
  const { pathname } = useLocation();
  const sidebarLayout = useShellLayout() !== 'narrow';
  const label = tab && !sidebarLayout ? t(MOBILE_TAB_LABEL_KEYS[tab]) : t('common.back');

  if (sidebarLayout && isTouchSidebarRoot(pathname)) return null;
  if (variant === 'round') {
    return (
      <button type="button" className="mobile-round-btn" onClick={goBack} aria-label={t('common.back')}>
        <ChevronLeft size={24} strokeWidth={2.4} aria-hidden="true" />
      </button>
    );
  }
  return (
    <button type="button" className="mobile-back-pill" onClick={goBack}>
      <ChevronLeft size={21} strokeWidth={2.4} aria-hidden="true" />
      <span>{label}</span>
    </button>
  );
}
