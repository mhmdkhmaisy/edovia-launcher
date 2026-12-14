# Changelog

All notable changes to this project are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.1.0] - 2026-12-14

### Added
- The first launcher. It reads which server it's for from `edovia-launcher.properties`, which Edovia writes into each server's copy (public values only), or from `-Dedovia.config`.
- The Modern Dark, Minimal and Gaming templates, drawn from the server's branding: title, tagline, accent, logo, background and window icon. It shows news, players online and a maintenance banner.
- Install, Update and Play. Manifests are verified with edovia-java-core 0.3.0, downloads are checked by hash with progress, and the client starts with its allowed Java options. The launcher minimizes once the client is running.
- One runnable jar with no other dependencies.