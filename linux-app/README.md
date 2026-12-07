# DJ Android → Linux desktop port

This folder is a separate Linux-native port built from the Android application's product direction and feature set. It does **not** run the Android APK, and it does not use the existing `web/app` desktop application.

The original Android application under `app/` remains independent and unchanged.

## Current Linux port

- Native Linux window and desktop packaging with Compose Desktop.
- Local music library: add individual files or scan a folder.
- Persistent local library paths and favourites.
- Java Sound playback with MP3, OGG/Vorbis and FLAC service-provider decoders.
- Main player with volume, pause/resume, stop and seek for local files.
- Two independent DJ decks with a software crossfader.
- Ten-band PCM equalizer and presets.
- Direct internet audio stream input for radio and online playback.
- Direct Quran recitation URL playback.
- Linux microphone device discovery, monitoring, echo and WAV recording.
- Arabic/English interface.

## Automated build validation

This source tree is also verified by the dedicated DJ Android-to-Linux GitHub Actions workflow.

## Build on Linux

Use JDK 21 or newer, then run from the repository root:

```bash
./gradlew -p linux-app test
./gradlew -p linux-app run
./gradlew -p linux-app packageDeb
```

The Debian package is written under `linux-app/build/compose/binaries/`.

## Platform differences still being ported

Android-specific capabilities do not exist as-is on Linux. The following need dedicated Linux adapters before the Linux edition can claim full Android feature parity:

- Android Media3 playback services, media notifications and audio-session routing.
- Third-party music catalogues and their dedicated search/download APIs.
- Cloud sync and Android sign-in handoff.
- Full Quran reader, reciter/surah catalogue and offline downloads.
- Advanced DJ sampler, beat sync, scratch, BPM analysis, waveform and crossfade matching.
- Advanced karaoke voice effects and device-specific Bluetooth routing.
- Android home-screen widgets and background workers.

These are explicitly tracked as porting work rather than hidden behind UI-only placeholders.
