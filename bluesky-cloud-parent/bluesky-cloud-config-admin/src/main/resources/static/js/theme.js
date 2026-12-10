// Runs in <head> so the theme is set before the first paint. Saved choice wins, else the OS setting.
// The toggle button itself is handled by js/ui.js ([data-theme-toggle], from dynamiccrud2).
(function () {
  var saved = null;
  try { saved = localStorage.getItem("theme"); } catch (e) {}
  var dark = saved ? saved === "dark" : window.matchMedia("(prefers-color-scheme: dark)").matches;
  document.documentElement.dataset.theme = dark ? "dark" : "light";
})();
