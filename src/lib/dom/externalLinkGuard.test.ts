import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const openExternalUrl = vi.fn(() => Promise.resolve());
vi.mock('@/lib/api/externalLink', () => ({ openExternalUrl }));

const { handleExternalLinkClick } = await import('./externalLinkGuard');

function clickOn(html: string, init: MouseEventInit = {}): MouseEvent {
  document.body.innerHTML = html;
  const target = document.body.querySelector('[data-target]') ?? document.body.firstElementChild!;
  const event = new MouseEvent('click', { bubbles: true, cancelable: true, button: 0, ...init });
  Object.defineProperty(event, 'target', { value: target });
  handleExternalLinkClick(event, window.location.origin);
  return event;
}

describe('handleExternalLinkClick', () => {
  beforeEach(() => openExternalUrl.mockClear());
  afterEach(() => { document.body.innerHTML = ''; });

  it('opens a remote web link in the browser instead of the web view', () => {
    const event = clickOn('<a href="https://www.last.fm/music/Band"><span data-target>Read more</span></a>');
    expect(event.defaultPrevented).toBe(true);
    expect(openExternalUrl).toHaveBeenCalledWith('https://www.last.fm/music/Band');
  });

  it('blocks other schemes without opening anything', () => {
    const event = clickOn('<a href="javascript:alert(1)">x</a>');
    expect(event.defaultPrevented).toBe(true);
    expect(openExternalUrl).not.toHaveBeenCalled();
  });

  it('leaves in-app links and anchors alone', () => {
    expect(clickOn(`<a href="${window.location.origin}/album/1">x</a>`).defaultPrevented).toBe(false);
    expect(clickOn('<a href="#top">x</a>').defaultPrevented).toBe(false);
    expect(openExternalUrl).not.toHaveBeenCalled();
  });

  it('does nothing when a component already handled the click', () => {
    document.body.innerHTML = '<a href="https://example.org">x</a>';
    const event = new MouseEvent('click', { bubbles: true, cancelable: true, button: 0 });
    Object.defineProperty(event, 'target', { value: document.body.firstElementChild });
    event.preventDefault();
    handleExternalLinkClick(event, window.location.origin);
    expect(openExternalUrl).not.toHaveBeenCalled();
  });
});
