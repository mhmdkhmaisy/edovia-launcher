# Changelog

All notable changes to this project are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses [Semantic Versioning](https://semver.org/).

## [Unreleased]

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