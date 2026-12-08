# DJ Desktop Studio – Linux Pro Edition (`linux-app`)

This standalone Gradle project under `linux-app/` is the native **Linux Desktop** version of the DJ application built with Kotlin, Compose Desktop, and a real-time Java Sound DSP engine.

## Core Capabilities

1. **Desktop UI & Customization**:
   - Multi-pane desktop interface matching the Android sections (`Library`, `Player`, `DJ Studio`, `Equalizer & FX`, `Online Music`, `AI Moods`, `Radio`, `Holy Quran`, `Mic / Karaoke`, `Settings & Updates`).
   - Customizable top toolbar (pin/unpin quick search, theme toggle, Arabic RTL / English LTR switch, audio device badge, and updater badge).
   - Dark & Light studio themes + 5 accent color palettes (`Electric Blue`, `Emerald Green`, `Sunset Amber`, `Royal Purple`, `Crimson Club`).
   - Compact/Mini mode, Full-Screen mode (`F11`), and keyboard shortcuts (`Space`, `Alt+Left/Right`, `F11`).

2. **Real-Time Graphical Equalizer & Audio DSP Effects (`DesktopDspEffects.kt`)**:
   - Interactive composite frequency-response curve (`20 Hz – 20 kHz`) + 10-band biquad peaking equalizer (`31 Hz – 16 kHz`) + Preamp + 12 professional presets + `.json` preset export/import.
   - 8 real-time stereo PCM effect processors routable to `Master`, `Deck A`, or `Deck B`:
     - **Reverb** (Freeverb-style comb + all-pass network: room size, damping, wet/dry mix)
     - **Flanger** (LFO-modulated fractional delay line: rate, depth, feedback, mix)
     - **Echo / Delay** (stereo delay line: delay ms, feedback, wet mix)
     - **Chorus** (quadrature stereo modulated delay: rate, depth, mix)
     - **Phaser** (4-stage cascaded all-pass sweep: rate, depth, feedback, mix)
     - **Distortion / Saturation** (soft-clip waveshaper + tone filter + gain compensation)
     - **Resonant Low-Pass & High-Pass Filters** (cutoff Hz, resonance Q)
     - **Sub-Bass Enhancer, Stereo Width (Mid/Side), Pan Balance, Auto-Gain Leveler & Brickwall Soft Limiter**.

3. **Dual-Deck Pro DJ Studio (`DesktopAudioEngine.kt` & `LinuxPagesDjAndSettings.kt`)**:
   - Independent `Deck A` & `Deck B` with simultaneous playback, variable pitch/tempo resampling (`±8%`, `±16%`, `±50%` + pitch bend), automatic BPM & Camelot harmonic key detection, and `SYNC`.
   - Interactive animated waveform canvas with beat-grid markers, 4 color-coded Hot Cues per deck, Beat Loops (`1/2` to `8` beats, In/Out, `½x`/`2x`), 3-band per-deck EQ with `KILL` switches, live stereo VU meters, and Headphone Cue (`PFL`) routing.
   - Crossfader with selectable curves (`Equal Power`, `Linear`, `Sharp Cut`), timed smooth transitions (`2s–16s`), Smart Auto-DJ, 8-Pad DJ Soundboard/Sampler, and Live Master WAV Mix Recording (`~/Music/DJ-Mixes/`).
   - **Main Player Transport:** Previous/Next track, 10-second seek backward/forward, persistent CUE marker, automatic next-track behavior, and a dedicated playback queue.
   - **Playlists & Queue:** Create, play, queue, delete, reorder, and add tracks to saved playlists; import/export M3U8; maintain a live queue across Library and Player pages.
   - **Playback Modes:** Sequential order, Shuffle, Repeat One, and Repeat All with automatic advancement at track end.

4. **AI Smart Music & Mood System + Unified Online Music (`OnlineAndMoodEngine.kt`)**:
   - 100% free local hybrid AI mood classification, anti-repetition playlist generator, and harmonic/BPM next-track transition recommender.
   - Unified Online Music page combining **Albumaty** (Arabic), **Audius** (English, Afro/Afrobeat, Sudanese), and **Hiba Music** (Classics & Oldies) into one continuous mixed discovery & playback experience.

5. **Live Radio Browser (`LinuxRadio.kt`)**:
   - Searches the live Radio Browser directory with dedicated Egypt, South Sudan and World views, text search, refresh, codec/bitrate details, and favorite stations persisted locally.
   - Tune in, add stations to the shared queue, load either DJ deck, and add a custom HTTP/HTTPS stream. Direct stream URLs and M3U/PLS playlist redirects are supported; playable formats still depend on the installed Java Sound decoders.
6. **Independent Native Linux Auto-Updater (`LinuxAutoUpdater.kt`)**:
   - Queries GitHub Releases for `mahmoudhindam9-stack/DJ`, strictly filtering for Linux releases (`android-linux-v*` / `linux-v*` with `.deb` assets matching host architecture) and ignoring Android `.apk` releases.
   - Supports startup & 6-hour periodic checks, manual check, Stable/Beta channels, automatic download, **SHA-256 verification**, pre-upgrade library backup & rollback, and installation after verification using PolicyKit or an interactive sudo terminal on FydeOS/Crostini.
   - Embeds the exact build/release version in the package so the updater recognizes an installed release and does not offer that same release again; restart the app after a successful package install to load the new code.

## Build, Test & Package Commands

```bash
# Run Linux unit tests
./gradlew -p linux-app test

# Run the Linux desktop application directly
./gradlew -p linux-app run

# Package native Linux Debian (.deb) installer
./gradlew -p linux-app packageDeb
```
