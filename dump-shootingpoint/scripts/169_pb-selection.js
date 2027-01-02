// [RECRIADO] Install in the head before UI boot, once per game document/frame.
// Do not cancel pointer/touch/mouse down, click, copy/paste, or gameplay keys.
(() => {
  const textTypes = new Set(["text", "search", "email", "url", "tel", "password", "number"]);
  function textField(node) {
    const el = node?.nodeType === 1 ? node : node?.parentElement;
    if (!el) return null;
    const field = el.closest("input, textarea");
    if (field) return !field.disabled && (field.tagName === "TEXTAREA" || textTypes.has(field.type)) ? field : null;
    if (!el.isContentEditable) return null;
    let host = el;
    while (host.parentElement?.isContentEditable) host = host.parentElement;
    return host;
  }
  function target(event) {
    return event.composedPath?.()[0] ?? event.target;
  }
  function clearChromeSelection() {
    const selection = window.getSelection();
    if (!selection || selection.isCollapsed) return;
    const field = textField(selection.anchorNode);
    // Preserve only a selection wholly inside the focused text field/editor.
    if (field && field === textField(selection.focusNode) && field === textField(document.activeElement)) return;
    selection.removeAllRanges();
  }
  document.addEventListener("selectstart", event => {
    if (!textField(target(event))) event.preventDefault();
  }, true);
  document.addEventListener("keydown", event => {
    if ((event.ctrlKey || event.metaKey) && !event.altKey && (event.code === "KeyA" || event.key.toLowerCase() === "a") && !textField(target(event))) {
      event.preventDefault();
      clearChromeSelection();
    }
  }, true);
  document.addEventListener("dragstart", event => {
    if (!textField(target(event))) event.preventDefault();
  }, true);
  // Covers browser menu Select All, cross-field ranges and stale selections after a UI change.
  document.addEventListener("selectionchange", clearChromeSelection);
})();
