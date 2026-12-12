# DUB NEXORA Browser

A modern Android WebView browser with Google search, multi-tabs, downloads, bookmarks, browsing history, desktop-site toggle, pinned website shortcuts, and quick links for Google Gemini and ChatGPT.

## Build
GitHub Actions builds a debug APK on pushes to the configured branches. Open **Actions → Build DUB NEXORA Browser APK** and download the `DUB-NEXORA-Browser-APK` artifact.

## Notes
- Uses Android System WebView, not a separately bundled Chromium engine.
- Downloads are saved under `Downloads/DUB NEXORA Browser` using Android Download Manager.
- Gemini and ChatGPT open as websites; sign-in and some functions depend on Android WebView compatibility and the services themselves.
- Download capacity depends on free phone/SD-card storage; no fixed 50 GB is reserved.