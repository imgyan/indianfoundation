(function () {
    const STORAGE_KEY = "ca-ui-theme";
    const ALLOWED_THEMES = ["minimalist", "cyberpunk", "glassmorphism"];

    function normalizeTheme(theme) {
        return ALLOWED_THEMES.includes(theme) ? theme : "minimalist";
    }

    function readCookieTheme() {
        const match = document.cookie.match(/(?:^|;\s*)ui-theme=([^;]+)/);
        return match ? decodeURIComponent(match[1]) : null;
    }

    function updateThemeButtons(activeTheme) {
        document.querySelectorAll(".theme-btn[data-set-theme]").forEach(btn => {
            const isMatch = btn.getAttribute("data-set-theme") === activeTheme;
            btn.classList.toggle("active", isMatch);
            btn.setAttribute("aria-pressed", String(isMatch));
        });
    }

    async function persistThemeToServer(theme) {
        try {
            const csrfResp = await fetch("/api/auth/csrf", { credentials: "same-origin" });
            if (!csrfResp.ok) return;
            const csrfData = await csrfResp.json();
            await fetch("/api/theme", {
                method: "POST",
                credentials: "same-origin",
                headers: {
                    "Content-Type": "application/json",
                    "X-XSRF-TOKEN": csrfData.token
                },
                body: JSON.stringify({ theme })
            });
        } catch (_) {}
    }

    function applyTheme(rawTheme, syncServer = true) {
        const theme = normalizeTheme(rawTheme);
        document.documentElement.setAttribute("data-theme", theme);
        try {
            localStorage.setItem(STORAGE_KEY, theme);
        } catch (_) {}
        document.cookie = `ui-theme=${encodeURIComponent(theme)}; path=/; max-age=31536000; SameSite=Lax`;
        updateThemeButtons(theme);
        if (syncServer) {
            persistThemeToServer(theme);
        }
    }

    window.applyAppTheme = function (theme) {
        applyTheme(theme, true);
    };

    document.addEventListener("DOMContentLoaded", () => {
        const currentAttr = document.documentElement.getAttribute("data-theme");
        const savedLocal = (() => {
            try { return localStorage.getItem(STORAGE_KEY); } catch (_) { return null; }
        })();
        const cookieTheme = readCookieTheme();
        const initialTheme = normalizeTheme(savedLocal || cookieTheme || currentAttr || "minimalist");
        applyTheme(initialTheme, false);

        document.querySelectorAll(".theme-btn[data-set-theme]").forEach(btn => {
            btn.addEventListener("click", () => {
                applyTheme(btn.getAttribute("data-set-theme"), true);
            });
        });
    });
})();
