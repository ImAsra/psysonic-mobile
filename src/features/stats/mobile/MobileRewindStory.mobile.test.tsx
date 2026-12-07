/**
 * Rewind on the phone: a story with one page at a time (tap, hold, swipe), then an
 * end screen that saves every page into the phone's photos.
 */
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent } from '@testing-library/react';
import { renderWithProviders } from '@/test/helpers/renderWithProviders';

const mocks = vi.hoisted(() => ({
  saveAllPages: vi.fn(),
  showToast: vi.fn(),
  render: vi.fn(async () => new Blob(['png'])),
}));

vi.mock('@/features/stats/utils/recapSlides/model', () => ({
  buildRecapSlides: () => [
    { key: 'intro', name: 'Intro' },
    { key: 'time', name: 'Listening time' },
    { key: 'artist', name: 'Artist' },
  ],
}));
vi.mock('@/features/stats/utils/recapSlides/funFacts', () => ({ nextFunFact: () => null }));
vi.mock('@/features/stats/components/RecapSlideView', () => ({
  default: ({ slide }: { slide: { name: string } }) => <div data-testid="slide">{slide.name}</div>,
}));
vi.mock('@/features/stats/utils/recapSlides/render', () => ({ renderRecapSlideBlob: mocks.render }));
vi.mock('@/lib/dom/toast', () => ({ showToast: mocks.showToast }));
vi.mock('@/features/stats/mobile/saveRewindImages', () => ({
  GalleryPermissionError: class GalleryPermissionError extends Error {},
  saveAllPages: mocks.saveAllPages,
}));

import MobileRewindStory, { PAGE_DURATION_MS } from './MobileRewindStory';
import { useRewindAnnouncementStore } from '@/features/stats/store/rewindStore';
import type { YearRecapData } from '@/features/stats/hooks/useYearRecapData';

const data = { year: 2026, recap: { totalListenedSec: 3600 } } as unknown as YearRecapData;

function stage() {
  return document.querySelector('.mobile-rewind__stage') as HTMLElement;
}

function press(x: number, y: number, endX = x, endY = y) {
  const el = stage();
  el.getBoundingClientRect = () => ({ width: 300, height: 600, left: 0, top: 0, right: 300, bottom: 600, x: 0, y: 0, toJSON: () => ({}) });
  fireEvent.pointerDown(el, { clientX: x, clientY: y });
  if (endX !== x || endY !== y) fireEvent.pointerMove(el, { clientX: endX, clientY: endY });
  fireEvent.pointerUp(el, { clientX: endX, clientY: endY });
}

const currentPage = () => document.querySelector('.mobile-rewind__page:not(.mobile-rewind__page--waiting)')?.textContent;

describe('MobileRewindStory', () => {
  beforeEach(() => {
    Object.values(mocks).forEach(m => m.mockClear());
    useRewindAnnouncementStore.setState({ announcedYear: null, reminderDismissedYear: null });
    window.matchMedia = vi.fn(() => ({ matches: false })) as unknown as typeof window.matchMedia;
  });
  afterEach(() => { vi.useRealTimers(); });

  it('shows one page at a time and, once it has settled, keeps the next one ready but hidden', () => {
    vi.useFakeTimers();
    renderWithProviders(<MobileRewindStory data={data} onClose={vi.fn()} />);
    expect(currentPage()).toBe('Intro');
    act(() => { vi.advanceTimersByTime(300); });
    const waiting = document.querySelector('.mobile-rewind__page--waiting');
    expect(waiting?.textContent).toBe('Listening time');
    expect(waiting?.getAttribute('aria-hidden')).toBe('true');
  });

  it('a tap on the right goes on, a tap on the left goes back', () => {
    renderWithProviders(<MobileRewindStory data={data} onClose={vi.fn()} />);
    press(250, 300);
    expect(currentPage()).toBe('Listening time');
    press(30, 300);
    expect(currentPage()).toBe('Intro');
  });

  it('a sideways swipe flips the page', () => {
    renderWithProviders(<MobileRewindStory data={data} onClose={vi.fn()} />);
    press(250, 300, 120, 310);
    expect(currentPage()).toBe('Listening time');
  });

  it('a swipe down closes the story', () => {
    const onClose = vi.fn();
    renderWithProviders(<MobileRewindStory data={data} onClose={onClose} />);
    press(150, 200, 155, 400);
    expect(onClose).toHaveBeenCalled();
  });

  it('holding a page pauses it and does not count as a tap', () => {
    vi.useFakeTimers();
    renderWithProviders(<MobileRewindStory data={data} onClose={vi.fn()} />);
    const el = stage();
    fireEvent.pointerDown(el, { clientX: 250, clientY: 300 });
    act(() => { vi.advanceTimersByTime(400); });
    const fill = document.querySelector('.mobile-rewind__progress .is-filling') as HTMLElement;
    expect(fill.style.animationPlayState).toBe('paused');
    fireEvent.pointerUp(el, { clientX: 250, clientY: 300 });
    expect(currentPage()).toBe('Intro');
  });

  it('starts paused with reduced motion', () => {
    window.matchMedia = vi.fn(() => ({ matches: true })) as unknown as typeof window.matchMedia;
    renderWithProviders(<MobileRewindStory data={data} onClose={vi.fn()} />);
    const fill = document.querySelector('.mobile-rewind__progress .is-filling') as HTMLElement;
    expect(fill.style.animationPlayState).toBe('paused');
    expect(fill.style.animationDuration).toBe(`${PAGE_DURATION_MS}ms`);
  });

  it('moves on when the progress fill ends, and after the last page shows the end screen', () => {
    renderWithProviders(<MobileRewindStory data={data} onClose={vi.fn()} />);
    // jsdom has no AnimationEvent, so React listens for the prefixed name.
    for (let i = 0; i < 3; i++) {
      const fill = document.querySelector('.mobile-rewind__progress .is-filling') as HTMLElement;
      act(() => { fill.dispatchEvent(new Event('webkitAnimationEnd', { bubbles: true })); });
    }
    expect(document.querySelector('.mobile-rewind-end__primary')).not.toBeNull();
    expect(useRewindAnnouncementStore.getState().reminderDismissedYear).toBe(2026);
  });

  it('saves every page at once from the end screen and says how far it got', async () => {
    mocks.saveAllPages.mockImplementation(async (pages: unknown[], render: (p: unknown, n: number) => Promise<unknown>, onSaved: (n: number) => void) => {
      for (let i = 0; i < pages.length; i++) {
        await render(pages[i], i + 1);
        onSaved(i + 1);
      }
    });
    renderWithProviders(<MobileRewindStory data={data} onClose={vi.fn()} />);
    press(250, 300);
    press(250, 300);
    press(250, 300);
    const save = document.querySelector('.mobile-rewind-end__primary') as HTMLButtonElement;
    await act(async () => { fireEvent.click(save); });
    expect(mocks.saveAllPages).toHaveBeenCalledTimes(1);
    expect(mocks.render).toHaveBeenCalledTimes(3);
    expect(mocks.showToast).toHaveBeenCalled();
    expect(document.querySelector('.mobile-rewind-end__status')?.getAttribute('role')).toBe('status');
  });

  it('a tap on "watch again" starts over', () => {
    renderWithProviders(<MobileRewindStory data={data} onClose={vi.fn()} />);
    press(250, 300);
    press(250, 300);
    press(250, 300);
    fireEvent.click(document.querySelector('.mobile-rewind-end__secondary') as HTMLButtonElement);
    expect(currentPage()).toBe('Intro');
  });
});
