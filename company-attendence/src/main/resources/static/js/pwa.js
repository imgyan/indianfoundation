(function () {
  "use strict";

  function addInstallButton() {
    const host = document.querySelector(".topbar > div:first-child")
      || document.querySelector(".login-topbar");
    if (!host || document.getElementById("pwaInstallButton")) return;

    const button = document.createElement("button");
    button.type = "button";
    button.id = "pwaInstallButton";
    button.className = "pwa-install-button";
    button.textContent = "Install app";
    button.setAttribute("aria-label", "Install Company Attendance app");

    button.addEventListener("click", async function () {
      if (window.matchMedia("(display-mode: standalone)").matches
          || navigator.standalone === true) {
        return;
      }

      if (window.deferredPwaInstallPrompt) {
        window.deferredPwaInstallPrompt.prompt();
        await window.deferredPwaInstallPrompt.userChoice;
        window.deferredPwaInstallPrompt = null;
        button.hidden = true;
        return;
      }

      alert("To install: open your browser menu and choose 'Install app' or 'Add to Home Screen'.");
    });

    host.appendChild(button);

    if (window.matchMedia("(display-mode: standalone)").matches
        || navigator.standalone === true) {
      button.hidden = true;
    }
  }

  window.addEventListener("beforeinstallprompt", function (event) {
    event.preventDefault();
    window.deferredPwaInstallPrompt = event;
    addInstallButton();
  });

  window.addEventListener("appinstalled", function () {
    window.deferredPwaInstallPrompt = null;
    const button = document.getElementById("pwaInstallButton");
    if (button) button.hidden = true;
  });

  if ("serviceWorker" in navigator) {
    window.addEventListener("load", function () {
      navigator.serviceWorker.register("/sw.js", { scope: "/" })
        .catch(function (error) {
          console.warn("PWA service worker registration failed:", error);
        });
    });
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", addInstallButton);
  } else {
    addInstallButton();
  }
})();
