<!-- Date: 2026-12-31 | Status: Early development | Why: README for the Soundsphere PC app -->
<div align="center">

<img src="assets/soundsphere/banner.svg" alt="Soundsphere for desktop. Your music, now on your computer." width="100%" />

<br/><br/>

![Status](https://img.shields.io/badge/status-early_development-1f6fe0?style=for-the-badge&labelColor=04101f)
![Platforms](https://img.shields.io/badge/for-Windows_·_Linux-2fb7d8?style=for-the-badge&labelColor=04101f)
[![License](https://img.shields.io/badge/license-GPL--3.0-2fd3c9?style=for-the-badge&labelColor=04101f)](LICENSE)

### The Soundsphere music app for your computer

[**Plan**](#plan) · [**Build**](#build-from-source) · [**Android app**](https://github.com/Hud-sonn/soundsphere) · [**Credits**](#credits)

</div>

> [!IMPORTANT]
> **There is nothing to download yet.** We are still building this. To listen on your phone today, get [Soundsphere for Android](https://github.com/Hud-sonn/soundsphere/releases/latest).

<img src="assets/soundsphere/divider.svg" alt="" width="100%" />

## Plan

- [ ] **Build and play:** the app runs on a computer and plays music
- [ ] **Soundsphere look:** our name, logo and colors
- [ ] **Your account:** sign in with the account you use on your phone
- [ ] **Sync:** the same playlists, likes and artists on phone and computer
- [ ] **Together:** Blend playlists and Listen Together
- [ ] **First beta:** installers for Windows and Linux

<img src="assets/soundsphere/divider.svg" alt="" width="100%" />

## Build from source

You need Eclipse Temurin JDK 25 (25.0.5.1 or newer) and the Android SDK.

```bash
git submodule update --init --recursive
./gradlew :desktopApp:run
```

More details are in [docs/development.md](docs/development.md) and [docs/desktop.md](docs/desktop.md).

## Credits

This app is built on [Metrolist](https://github.com/MetrolistGroup/Metrolist) 14.2.1. Thank you to the Metrolist team and its contributors, whose work makes this possible. Soundsphere is a separate project: please report problems with this app to us, not to them.

It is not affiliated with, funded, authorized or endorsed by YouTube or Google LLC.

Licensed under [GPL-3.0](LICENSE).
