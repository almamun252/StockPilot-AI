(() => {
  if (window.StockPilotCaptureGuard) {
    window.StockPilotCaptureGuard.refresh();
    return;
  }
  const native = window.StockPilotCapture;
  if (!native || typeof native.protect !== "function") return;
  const protectedRoutes = ["/login", "/register", "/profile", "/users", "/settings/ai"];
  const secretInputs = 'input[type="password"],input[autocomplete="current-password"],input[autocomplete="new-password"],input[autocomplete="one-time-code"],input[name*="password" i],input[name*="apikey" i],input[name*="api-key" i],input[name*="secret" i],input[name*="token" i],textarea[name*="apikey" i]';
  function refresh() {
    const path = location.pathname.toLowerCase();
    const credentialPage = protectedRoutes.some(route => path === route || path.startsWith(route + "/"));
    // Only presence/route information crosses the bridge. Secret values are never read.
    native.protect(credentialPage || !!document.querySelector(secretInputs));
  }
  for (const name of ["pushState", "replaceState"]) {
    const original = history[name];
    history[name] = function (...args) {
      // Synchronous native acknowledgement precedes navigation or the next DOM paint.
      native.protect(true);
      const result = original.apply(this, args);
      requestAnimationFrame(refresh);
      return result;
    };
  }
  addEventListener("popstate", () => { native.protect(true); requestAnimationFrame(refresh); }, true);
  new MutationObserver(refresh).observe(document.documentElement, {
    subtree: true, childList: true, attributes: true,
    attributeFilter: ["type", "name", "autocomplete"]
  });
  window.StockPilotCaptureGuard = { refresh };
  refresh();
})();
