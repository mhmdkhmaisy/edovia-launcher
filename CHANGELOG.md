# Changelog

All notable changes to this project are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.7.0] - 2026-12-27

Pictures of news posts need Edovia 0.80. With an older Edovia, news shows without them.

### Added
- News posts show their picture. The latest post gets a wide card, the others stand side by side, each with its title, date and the start of its text. The whole card opens the post, with the mouse or the keyboard.
- A large picture behind the whole window: the server's own background, or the theme's, tinted in the server's accent.
- WebP pictures work. A logo or background uploaded as WebP was left out before.

### Changed
- All three themes match the website's new ones: colours, frames, buttons and the website's own fonts, which now come with the launcher instead of depending on what the player has installed.
- Text on the accent is always readable: an accent that comes close is darkened just enough, a bright one gets dark text. Accent-coloured text, status colours and disabled buttons follow the same rule.
- The full window is 1120 x 700 (was 1060 x 660). News comes before What's new.
- The focused control has a visible outline when you use the keyboard.

### Fixed
- Text no longer gets cut off or sits off centre on displays scaled to 125% or more.
- A server name or tagline with `&` or `<` in it shows as written.

## [0.6.0] - 2026-12-19

The note needs Edovia 0.60 or later. Self-updating needs an Edovia that serves its launcher as client `00000000000000000000000000`. With an older Edovia nothing changes.

### Added
- The launcher keeps itself up to date. It downloads the version Edovia offers in the background, checked like a game (signed manifest, trusted key, SHA-256), and uses it from the next start. Works for the plain jar and the Windows installer. The installed copy and the server's settings are never changed: if an update can't be opened, the installed launcher runs, and after three failed tries that version is skipped.
- The launcher from a Windows installer asks Edovia for a note (`GET /servers/{id}/launcher?edition=windows`, `data.notice`). When there is one, both layouts show it and count down (at most 60 seconds) before the game starts. Updates and downloads aren't held up, and it never waits offline. Edovia sends one when the server's plan no longer includes the Windows launcher. The plain jar never asks.
- Windows installers start the launcher with `-Dedovia.edition=windows`.

## [0.5.0] - 2026-12-17

### Changed
- The launcher's window and taskbar show the new Edovia crest while the server's look loads, and whenever the server has no icon or logo of its own (before, it was Java's default icon).
- Windows installers of servers without an icon use the Edovia crest in place of a letter in the accent colour.
- The README shows the Edovia crest and links to edovia.app.
- Requires edovia-java-core 0.6.0.

## [0.4.0] - 2026-12-15

### Added
- Windows installer: a per-server `Setup.exe` with the server's name and icon, Start menu and desktop shortcuts and an uninstaller, built by the new `windows-installer` workflow. It bundles a Java for the launcher and the Java the owner picked for the game (8, 11, 17, 21 or 25), so players don't install Java. Unsigned for now; `packaging/windows/sign.ps1` is the signing hook.
- `client_java` in the launcher settings: a bundled Java home, relative to the settings file, that the game starts with.

### Changed
- Settings given with `-Dedovia.config` are read relative to that file.
- Requires edovia-java-core 0.5.0.

## [0.3.0] - 2026-12-15

Needs Edovia 0.17 or later for the website themes; with an older Edovia it picks the closest theme.

### Added
- The launcher uses the server's website theme: Nightfall, Arena or Daybreak, tinted with the server's colour, so it looks like the website.
- New design: its own window frame with settings, minimize and close; game cards that say Install, Update or Ready; a banner with the server's status; What's new and news cards; a slim progress bar; and a Play now button shaped like the website's.
- Auto-launch and Auto-close boxes next to Play now. A new Settings panel has both, plus Repair game files and Open game folder.
- Compact layout: a small splash with no buttons that checks for updates, downloads them and starts the game by itself, like a classic game launcher. It works offline too.
- Every launch opens with a small splash in the server's last-seen look while Edovia is asked for the latest.

### Changed
- Auto-close replaces the 0.2.0 "after the game starts" choice. Closing now has a 3-second countdown; untick Auto-close during it to keep the launcher open.
- Requires edovia-java-core 0.4.0.

## [0.2.0] - 2026-12-15

### Added
- Updates on open: the launcher checks the selected client when it starts (and when another client is picked), and downloads what changed in the background. Play is then instant. If the check fails but the client is installed, it says so and lets you play anyway.
- "What's new in v…" shows the version's notes from the dashboard.
- Offline play: the launcher remembers the server's look and how to start each client it installed and verified (`launcher.properties` in the data folder). When Edovia can't be reached, it shows an Offline banner and still starts installed clients.
- After the game starts the launcher closes with a 5-second countdown, minimizes, or stays open, chosen under Settings.

## [0.1.0] - 2026-12-14

### Added
- The first launcher. It reads which server it's for from `edovia-launcher.properties`, which Edovia writes into each server's copy (public values only), or from `-Dedovia.config`.
- The Modern Dark, Minimal and Gaming templates, drawn from the server's branding: title, tagline, accent, logo, background and window icon. It shows news, players online and a maintenance banner.
- Install, Update and Play. Manifests are verified with edovia-java-core 0.3.0, downloads are checked by hash with progress, and the client starts with its allowed Java options. The launcher minimizes once the client is running.
- One runnable jar with no other dependencies.