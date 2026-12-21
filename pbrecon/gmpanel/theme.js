// Applied before first paint so the saved theme does not flash. Dark is the default of this design.
try {
  const saved = localStorage.getItem('gm-theme-v3');
  if (saved === 'light' || saved === 'dark') document.documentElement.dataset.theme = saved;
} catch (e) { /* storage unavailable: keep default */ }
