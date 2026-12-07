import { beforeEach, describe, expect, it } from 'vitest';
import { act, fireEvent } from '@testing-library/react';
import { renderWithProviders } from '@/test/helpers/renderWithProviders';
import { resetAllStores } from '@/test/helpers/storeReset';
import { requestOpenSearch } from '@/lib/dom/openSearch';
import { forgetSearchReturn, rememberSearchReturn } from '@/features/mobileShell/utils/searchReturn';
import MobileSearchHost from './MobileSearchHost';

const overlay = () => document.querySelector('.mobile-search-overlay');

describe('MobileSearchHost', () => {
  beforeEach(() => {
    resetAllStores();
    forgetSearchReturn();
  });

  it('opens the search for every caller and tells it the search was taken', () => {
    renderWithProviders(<MobileSearchHost />);
    expect(overlay()).toBeNull();
    let handled = false;
    act(() => { handled = requestOpenSearch(); });
    expect(handled).toBe(true);
    expect(overlay()).not.toBeNull();
  });

  it('a fresh search starts empty and forgets the way back to an old one', () => {
    rememberSearchReturn('old query', 'some-page');
    renderWithProviders(<MobileSearchHost />);
    act(() => { requestOpenSearch(); });
    expect((document.querySelector('.mobile-search-input') as HTMLInputElement).value).toBe('');
  });

  it('closes again', () => {
    renderWithProviders(<MobileSearchHost />);
    act(() => { requestOpenSearch(); });
    fireEvent.click(document.querySelector('.mobile-search-cancel') as HTMLElement);
    expect(overlay()).toBeNull();
  });

  it('a back step onto the page under the search brings the search back with its query', () => {
    // A memory router's first entry arrives as a back step (POP) with the key "default".
    rememberSearchReturn('glass harbour', 'default');
    renderWithProviders(<MobileSearchHost />);
    expect((document.querySelector('.mobile-search-input') as HTMLInputElement).value).toBe('glass harbour');
  });

  it('without the host nobody takes the search', () => {
    expect(requestOpenSearch()).toBe(false);
  });
});
