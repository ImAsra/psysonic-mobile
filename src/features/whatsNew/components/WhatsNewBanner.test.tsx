import { beforeEach, describe, expect, it } from 'vitest';
import { screen } from '@testing-library/react';
import { version } from '@/../package.json';
import { renderWithProviders } from '@/test/helpers/renderWithProviders';
import { resetAllStores } from '@/test/helpers/storeReset';
import { useAuthStore } from '@/store/authStore';
import WhatsNewBanner from './WhatsNewBanner';

describe('WhatsNewBanner', () => {
  beforeEach(() => {
    resetAllStores();
    useAuthStore.setState({ showChangelogOnUpdate: true, lastSeenChangelogVersion: '0.0.0' });
  });

  it('the collapsed sidebar button is named, not only a tooltip', () => {
    renderWithProviders(<WhatsNewBanner collapsed />);
    expect(screen.getByRole('button', { name: `What's new in v${version}` })).toBeInTheDocument();
  });
});
