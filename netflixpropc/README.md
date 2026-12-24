# Netflix Pro PC (`netflixpropc`)

Windows x64 desktop adaptation of the Netflix Pro Android TV app (`.NET Framework 4.8` + Microsoft Edge WebView2 + `hls.js`).

## Features

- **Startup Sign-In & Session Persistence**: TV-style `Sign in to your TV` screen with on-screen keyboard and Firebase email/password authentication. Sessions are encrypted locally with Windows DPAPI (`%LOCALAPPDATA%\NetflixProDesktop\session.dat`) and refreshed automatically across restarts. Guest browsing remains available.
- **TV Reel Interface**: Home banner with TMDB title logos and light-banner contrast, rotating poster wheel, Browse, Explore, Profiles (with synced TV avatars), and TV-style profile dropdown menu.
- **Search & Discovery**: Matches the TV `ReelSearch` layout with 6×6 keypad, live debounced TMDB `search/multi` + `discover/movie` & `discover/tv` genre cycling, hero preview, and poster strip.
- **Details Screen**: TMDB title logo, Watch Arc progress indicator, rating/release badges (`IN THEATERS` / `COMING ...` / `Remind me`), `Created by` / `Directed by` byline, Season selector, 16:9 episode cards with still hover previews, Cast avatars, and recommendations.
- **Unified Sync & Watch Together**: Syncs `my_list`, `desktop_ratings`, profiles (`profiles/sync`), and TV-compatible `continue_watching` (both profile-nested and flat account mirrors, honoring `lastWatchedTimestamp` and `isRemoved` tombstones), plus **Watch Together & TV handoff** (`viewing/session`).
- **Playback**: Local video playback (MP4/WebM/MKV) with 12-frame `Scenes` scrubber, SRT/VTT subtitles, intro-skip markers, and next-episode auto-advance. Cloud playback verifies membership and screen leases in parallel with candidate resolution, uses the TV app's primary `net89.cc` route with `/files/220884` waiting-video rejection, caches verified show/episode IDs, and streams HLS through a token-gated loopback header proxy with `hls.js` subtitle/audio switching.

## Controls

- **Arrows**: Spin the reel, change rows, move focus. **Enter**: Select. **Up** on the first row opens header navigation. **Escape**: Back.
- **Ctrl+F**: Search. **Ctrl+O**: Import local videos (`Show S01E01.mp4` groups episodes automatically). **F11**: Full screen.
- **Player**: `Space` play/pause, `Left`/`Right` ±10s, `M` mute, `C` subtitles.

## Build and Test

Run from `netflixpropc\` inside the `netflix-tv` checkout in PowerShell:

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

The build script downloads and checksum-verifies the pinned Microsoft WebView2 SDK (`1.0.2903.40`) and `hls.js` (`1.6.13`), copies TV branding/artwork and `advertising-video/catalogue.json`, and compiles `bin\NetflixPro.exe`. Launch `bin\NetflixPro.exe` with `bin\` intact.

- **Keys/Config**: Reads `TMDB_API_KEY` and `NETFLIXPRO_FIREBASE_KEY` from the environment, or automatically from the parent checkout's `app\build.gradle.kts` and `app\google-services.json`. No secrets or API keys are committed in this folder.
- **End-to-End Smoke Test**: Run `.\build.ps1 -TestBuild` and start `bin\NetflixPro.exe` with `netflixpropc\` as the working directory. It runs UI, WebM, HLS, TMDB, identity, and stream checks using an isolated profile and writes `result.json` + screenshots. Run `.\build.ps1` again to restore the release executable.
