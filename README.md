# WM Media Player (Android) — v1.9.64

### https://watchmong.com/

**appsonlab (`© 2026 appsonlab`)** — Lightweight native Kotlin + Jetpack Compose + Media3 ExoPlayer media player for Android phones, tablets, and foldables. Free & ad-free.

> **Download APK:** [WM Media Player v1.9.64 (Releases)](https://github.com/cukids/WM-Media-Player/releases/tag/v1.9.64)  
> Google Play Store release is currently in review.  
> Korean documentation: [README_KO.md](README_KO.md)

## Screenshots

| Home | HDMI / Dolby Atmos | Settings | Themes |
| :---: | :---: | :---: | :---: |
| ![Home](docs/images/01_home_en.png) | ![HDMI & Dolby Atmos](docs/images/02_hdmi_atmos_en.png) | ![Settings](docs/images/03_settings_en.png) | ![Themes](docs/images/04_themes_en.png) |

## Features & Highlights
- **Local & Personal NAS Playback**: Play local folders alongside SMB2/3, UPnP/DLNA, FTP/FTPS, SFTP, WebDAV/S, and direct stream URLs with automatic Wi-Fi discovery. Original filenames are preserved.
- **Media3 ExoPlayer Engine**: H.264, HEVC (H.265), VP9, and AV1 playback with selectable HW/SW decoders per codec.
- **Real-time GPU AI Video Upscaler**: Standard / Strong 4K AI modes sharpen SD, HD, and FHD video up to 4K.
- **Cinema-Style Playback**: Default pure black letterbox bars (optional Ambient Mode), plus official 4K UHD, HDR10+, Dolby Vision, Dolby Atmos, and DTS-HD codec badges.
- **HDMI / Chromecast Passthrough & DLNA Casting**: Stream directly to Chromecast, Google TV, and DLNA smart TVs.
- **OpenSubtitles Integration**: Auto-load local/network subtitles or search Korean, English, or all languages online with live size, color, background opacity, and sync controls.
- **Library & UI**: Director & cast profile cards, Dark / Light / Liquid Glass UI, and Korean / English language switching.

## What's New in v1.9.64
- Added real-time GPU **AI Video Upscaler** (Standard / Strong 4K AI) in Video Settings
- Improved OpenSubtitles search accuracy (latest release priority, translated subtitles, full language list, automatic English fallback)
- Added director & cast profile cards and person detail views in Library
- Default pure black letterbox bars with optional Ambient Mode in Settings > General
- Added official 4K UHD, HDR, video/audio codec logo badges in the bottom bar (shown at start and every 30 min for 20s)

## Build & Configuration
1. Copy `local.properties.example` to `local.properties` and configure your API keys:
   - `OPENSUBTITLES_API_KEY=...`
   - `WATCHMONG_PLAYER_API_KEY=...`
2. Open in Android Studio and build with JDK 17 (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`).

## Feedback & Contact
support@appsonlab.com

*Note: WM Media Player plays only your local files and personal network servers (NAS). It does not provide or stream copyrighted content.*
