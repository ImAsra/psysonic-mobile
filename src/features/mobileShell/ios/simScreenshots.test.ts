import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

// The page side of the iPad screenshot job's debug hook (src-tauri/src/ios/sim_screenshots.rs).
const script = readFileSync(resolve(process.cwd(), 'src-tauri/src/ios/sim_screenshots.js'), 'utf8');

type TestWindow = Window & {
  __psySimTest?: { login: string | null; route: string | null };
  __psySimTestStarted?: boolean;
  __psySimTestDone?: Promise<void>;
};
const win = window as TestWindow;

/** What the Rust side does: set the test, then evaluate the script (again and again). */
async function offer(test: { login: string | null; route: string | null }, times = 1) {
  win.__psySimTest = test;
  for (let i = 0; i < times; i++) new Function(script)();
  const done = win.__psySimTestDone;
  await vi.runAllTimersAsync();
  await done;
}

function loginForm(onConnect: (values: Record<string, string>) => void, loginWorks = true) {
  document.body.innerHTML = `
    <input id="login-url" /><input id="login-username" /><input id="login-password" type="password" />
    <button id="login-connect-btn">Connect</button>`;
  const typed: string[] = [];
  for (const input of document.querySelectorAll('input')) {
    input.addEventListener('input', () => typed.push(input.id));
  }
  document.getElementById('login-connect-btn')!.addEventListener('click', () => {
    const value = (id: string) => (document.getElementById(id) as HTMLInputElement).value;
    onConnect({ url: value('login-url'), username: value('login-username'), password: value('login-password') });
    if (loginWorks) document.body.innerHTML = '<main class="app-shell"></main>';
  });
  return typed;
}

const LOGIN = JSON.stringify({ url: 'http://127.0.0.1:4533', username: 'admin', password: 'p"w<\\>' });

describe('sim screenshot page script', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    window.history.replaceState(null, '', '/');
  });
  afterEach(() => {
    vi.useRealTimers();
    delete win.__psySimTest;
    delete win.__psySimTestStarted;
    delete win.__psySimTestDone;
    document.body.innerHTML = '';
  });

  it('fills the login form through input events and sends it', async () => {
    const connect = vi.fn();
    const typed = loginForm(connect);
    await offer({ login: LOGIN, route: null });
    expect(connect).toHaveBeenCalledWith({ url: 'http://127.0.0.1:4533', username: 'admin', password: 'p"w<\\>' });
    expect(typed).toEqual(['login-url', 'login-username', 'login-password']);
  });

  it('opens the page once logged in', async () => {
    loginForm(() => {});
    const popstate = vi.fn();
    window.addEventListener('popstate', popstate);
    await offer({ login: LOGIN, route: '/album/a1' });
    window.removeEventListener('popstate', popstate);
    expect(window.location.pathname).toBe('/album/a1');
    expect(popstate).toHaveBeenCalledTimes(1);
  });

  it('waits for the login form while the start screen shows', async () => {
    const connect = vi.fn();
    document.body.innerHTML = '<div class="splash"></div>';
    setTimeout(() => loginForm(connect), 5000);
    await offer({ login: LOGIN, route: '/album/a1' });
    expect(connect).toHaveBeenCalledTimes(1);
    expect(window.location.pathname).toBe('/album/a1');
  });

  it('stays on the login page when the login fails', async () => {
    const connect = vi.fn();
    loginForm(connect, false);
    await offer({ login: LOGIN, route: '/album/a1' });
    expect(connect).toHaveBeenCalledTimes(1);
    expect(window.location.pathname).toBe('/');
  });

  it('skips the login when an earlier launch already logged in', async () => {
    document.body.innerHTML = '<main class="app-shell"></main>';
    await offer({ login: LOGIN, route: '/album/a1' });
    expect(window.location.pathname).toBe('/album/a1');
  });

  it('runs once per page however often it is offered', async () => {
    const connect = vi.fn();
    loginForm(connect);
    await offer({ login: LOGIN, route: null }, 3);
    expect(connect).toHaveBeenCalledTimes(1);
  });

  it('ignores a login it cannot read', async () => {
    const connect = vi.fn();
    loginForm(connect);
    await offer({ login: '{not json', route: null });
    expect(connect).not.toHaveBeenCalled();
  });

  it('does nothing without a test', () => {
    const connect = vi.fn();
    loginForm(connect);
    new Function(script)();
    expect(win.__psySimTestStarted).toBeUndefined();
    expect(connect).not.toHaveBeenCalled();
  });
});
