/**
 * Service worker Manifest V3.
 * Ouvre le panneau latéral SpyLens quand l'utilisateur clique sur l'icône.
 */

// Active le panneau latéral globalement au démarrage
chrome.runtime.onInstalled.addListener(() => {
  chrome.sidePanel.setOptions({
    path: "src/panel/index.html",
    enabled: true,
  });
});

// Ouvre le panneau quand l'utilisateur clique sur l'icône
chrome.action.onClicked.addListener((tab) => {
  if (tab.id == null) return;
  chrome.sidePanel.open({ tabId: tab.id });
});
