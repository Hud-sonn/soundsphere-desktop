<!-- Date: 2027-01-01 | Status: Beta | Why: README for the Soundsphere PC app -->
<div align="center">

<img src="assets/soundsphere/banner.svg" alt="Soundsphere for desktop. Your music, now on your computer." width="100%" />

<br/><br/>

![Status](https://img.shields.io/badge/status-beta-1f6fe0?style=for-the-badge&labelColor=04101f)
![Platforms](https://img.shields.io/badge/for-Windows_·_Linux-2fb7d8?style=for-the-badge&labelColor=04101f)
[![License](https://img.shields.io/badge/license-GPL--3.0-2fd3c9?style=for-the-badge&labelColor=04101f)](LICENSE)

### The Soundsphere music app for your computer

[**Download**](https://github.com/Hud-sonn/soundsphere-desktop/releases) · [**Plan**](#plan) · [**Build**](#build-from-source) · [**Android app**](https://github.com/Hud-sonn/soundsphere) · [**Credits**](#credits)

</div>

> [!IMPORTANT]
> **This is a beta, so things can still go wrong.** Get it for Windows or Linux from [Releases](https://github.com/Hud-sonn/soundsphere-desktop/releases), and report problems in our WhatsApp group: open the account menu, then About. On a phone, use [Soundsphere for Android](https://github.com/Hud-sonn/soundsphere/releases/latest).

<img src="assets/soundsphere/divider.svg" alt="" width="100%" />

## Plan

- [x] **Build and play:** the app runs on a computer and plays music
- [x] **Soundsphere look:** our name, logo and colors
- [x] **Your account:** sign in with the account you use on your phone
- [x] **Sync:** the same playlists, likes and artists on phone and computer
- [x] **Together:** Blend playlists and Listen Together
- [x] **First beta:** installers for Windows and Linux
- [ ] **One project:** the Android app moves here too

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
