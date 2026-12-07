import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { screen } from '@testing-library/react';
import { renderWithProviders } from '@/test/helpers/renderWithProviders';
import { resetAllStores } from '@/test/helpers/storeReset';
import { fakeWindowWidth } from '@/test/helpers/windowWidth';
import { resetShellLayoutQueriesForTests } from '@/features/mobileShell/hooks/useShellLayout';
import MobileBackButton from './MobileBackButton';

describe('MobileBackButton', () => {
  let win: ReturnType<typeof fakeWindowWidth>;

  beforeEach(() => {
    resetAllStores();
    resetShellLayoutQueriesForTests();
  });
  afterEach(() => {
    win.restore();
    resetShellLayoutQueriesForTests();
  });

  it('phone: names the tab it leads back to', () => {
    win = fakeWindowWidth(390);
    renderWithProviders(<MobileBackButton />, { route: '/albums' });
    expect(screen.getByRole('button', { name: 'Library' })).toBeInTheDocument();
  });

  it('tablet: a page the sidebar opens has no back button', () => {
    win = fakeWindowWidth(834);
    const { container } = renderWithProviders(<MobileBackButton />, { route: '/albums' });
    expect(container).toBeEmptyDOMElement();
  });

  it('tablet: deeper pages say Back, there are no tabs to name', () => {
    win = fakeWindowWidth(1194);
    renderWithProviders(<MobileBackButton />, { route: '/genres/rock' });
    expect(screen.getByRole('button', { name: 'Back' })).toBeInTheDocument();
  });

  it('tablet: the round chevron over detail heroes stays', () => {
    win = fakeWindowWidth(834);
    renderWithProviders(<MobileBackButton variant="round" />, { route: '/album/a1' });
    expect(screen.getByRole('button', { name: 'Back' })).toBeInTheDocument();
  });
});
