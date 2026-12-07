// Debug simulator builds only: the login and the page for the iPad screenshot job (see
// sim_screenshots.rs). `window.__psySimTest` = { login: '<json>' | null, route: '<path>' | null }
// is set just before; offered again and again, this runs once per page load.
(() => {
  const test = window.__psySimTest;
  if (!test || window.__psySimTestStarted || !document.body) return;
  window.__psySimTestStarted = true;

  const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
  const waitFor = async (check, timeoutMs) => {
    for (let waited = 0; ; waited += 200) {
      const found = check();
      if (found || waited >= timeoutMs) return found;
      await sleep(200);
    }
  };
  // React keeps its own copy of an input's value: set it through the native setter, then
  // tell React with an input event.
  const type = (input, value) => {
    const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
    setter.call(input, value);
    input.dispatchEvent(new window.Event('input', { bubbles: true }));
  };
  const parse = text => {
    try {
      return JSON.parse(text);
    } catch {
      return null;
    }
  };

  const loginForm = () => document.getElementById('login-url');
  const shell = () => document.querySelector('.app-shell');

  window.__psySimTestDone = (async () => {
    // The page may still be the start screen: wait for the login form or, logged in from an
    // earlier launch, for the app itself.
    const login = test.login ? parse(test.login) : null;
    await waitFor(() => loginForm() || shell(), 45000);
    const url = loginForm();
    const username = document.getElementById('login-username');
    const password = document.getElementById('login-password');
    if (login && url && username && password) {
      type(url, login.url);
      type(username, login.username);
      type(password, login.password);
      await sleep(300);
      document.getElementById('login-connect-btn')?.click();
    }
    if (!(await waitFor(shell, 30000))) return;
    if (test.route && window.location.pathname !== test.route) {
      await sleep(1000);
      window.history.pushState(null, '', test.route);
      window.dispatchEvent(new window.PopStateEvent('popstate'));
    }
  })();
})();
