import { useLocation, useNavigate } from 'react-router';
import { useTranslation } from 'react-i18next';
import { Shuffle, TrendingUp } from 'lucide-react';
import PsysonicLogo from '@/ui/PsysonicLogo';
import SantaHat from '@/ui/SantaHat';
import NewYearFireworks from '@/ui/NewYearFireworks';
import { useBrandDecoration } from '@/lib/seasonal/brandDecoration';
import { useAuthStore } from '@/store/authStore';
import { useOfflineBrowseActive } from '@/features/offline';
import type { ConnectionStatus } from '@/lib/hooks/useConnectionStatus';
import MobileHeaderActions from '@/features/mobileShell/components/MobileHeaderActions';
import MobileBackButton from '@/features/mobileShell/components/MobileBackButton';
import MobilePullToRefresh from '@/features/mobileShell/components/MobilePullToRefresh';
import { useShellLayout } from '@/features/mobileShell/hooks/useShellLayout';
import { hasOwnMobileHeader, isMobileTabRoot } from '@/features/mobileShell/utils/mobileTabs';
import { isTouchSidebarRoot } from '@/features/mobileShell/utils/sidebarRoutes';

interface Props {
  serverName: string;
  connStatus: ConnectionStatus;
  isLan: boolean;
}

function MainstageHeader(props: Props) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const randomNavMode = useAuthStore(s => s.randomNavMode);
  const brandDecoration = useBrandDecoration();
  // In the sidebar layouts the wordmark is in the sidebar and the buttons are in the top bar.
  const sidebarLayout = useShellLayout() !== 'narrow';
  // Mix and Most Played come from the server; offline the Mainstage shows only what is on the device.
  const offline = useOfflineBrowseActive();
  const mixHub = randomNavMode === 'hub';
  const mixRoute = mixHub ? '/random' : '/random/mix';

  return (
    <header className="mobile-mainstage-header">
      <MobilePullToRefresh />
      {!sidebarLayout && (
        <div className="mobile-mainstage-header__brand">
          {/* Seasonal decoration on the wordmark, as on the desktop sidebar: hat on the "P", fireworks behind the waves. */}
          <span className="mobile-brand-mark">
            <PsysonicLogo className="mobile-mainstage-header__logo" gradientIdSuffix="mobile-mainstage" />
            {brandDecoration === 'santaHat' && <SantaHat className="mobile-brand-hat" />}
            {brandDecoration === 'newYear' && <NewYearFireworks className="mobile-brand-fireworks" />}
          </span>
          {/* Two spacers: the chip sits centred between the logo and the round buttons. */}
          <span className="mobile-mainstage-header__spacer" />
          <MobileHeaderActions {...props} />
        </div>
      )}
      <h1 className="mobile-large-title">{t('sidebar.mainstage')}</h1>
      {!offline && (
        <div className="mobile-quick-cards">
          <button type="button" className="mobile-quick-card" onClick={() => navigate(mixRoute)}>
            <span className="mobile-quick-card__icon"><Shuffle size={20} aria-hidden="true" /></span>
            <span>{t(mixHub ? 'sidebar.randomPicker' : 'sidebar.randomMix')}</span>
          </button>
          <button type="button" className="mobile-quick-card" onClick={() => navigate('/most-played')}>
            <span className="mobile-quick-card__icon"><TrendingUp size={20} aria-hidden="true" /></span>
            <span>{t('sidebar.mostPlayed')}</span>
          </button>
        </div>
      )}
    </header>
  );
}

/** Route-dependent top of the scroll area: brand header on Mainstage, back bar on sub-pages. */
export default function MobileTopBar(props: Props) {
  const { pathname } = useLocation();
  // Tablets: a page the sidebar opens is a top level and needs no back bar.
  const sidebarRoot = useShellLayout() !== 'narrow' && isTouchSidebarRoot(pathname);
  if (pathname === '/') return <MainstageHeader {...props} />;
  if (sidebarRoot || isMobileTabRoot(pathname) || hasOwnMobileHeader(pathname)) return null;
  return (
    <div className="mobile-back-bar">
      <MobileBackButton />
    </div>
  );
}
