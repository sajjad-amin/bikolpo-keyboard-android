<div align="center">

<a href="https://play.google.com/store/apps/details?id=com.sajjadamin.bikolpo">
  <img src="docs/assets/og-image.png" alt="Bikolpo — 100% Offline, Voice-First Multilingual Keyboard for Android" width="760" style="border-radius: 16px;" />
</a>

<br /><br />

<img src="docs/assets/logo.png" alt="Bikolpo App Icon" width="96" />

# Bikolpo (বিকল্প)

**100% Offline, Voice-First Multilingual Keyboard for Android**

<p>
  <a href="https://play.google.com/store/apps/details?id=com.sajjadamin.bikolpo">
    <img src="https://img.shields.io/badge/Google%20Play-com.sajjadamin.bikolpo-E94B35?style=for-the-badge&logo=google-play&logoColor=white" alt="Get it on Google Play" />
  </a>
  <img src="https://img.shields.io/badge/Version-v1.1.1-F97316?style=for-the-badge" alt="Version v1.1.1" />
  <img src="https://img.shields.io/badge/Privacy-100%25%20Offline-16A34A?style=for-the-badge" alt="100% Offline" />
  <img src="https://img.shields.io/badge/Languages-5%20Scripts-1E293B?style=for-the-badge" alt="5 Languages" />
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%E2%80%9336)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
</p>

<p>
  <a href="https://play.google.com/store/apps/details?id=com.sajjadamin.bikolpo"><strong>Get it on Google Play</strong></a>
  &nbsp;·&nbsp;
  <a href="https://sajjad-amin.github.io/bikolpo-keyboard-android/"><strong>Homepage</strong></a>
  &nbsp;·&nbsp;
  <a href="https://sajjad-amin.github.io/bikolpo-keyboard-android/privacy.html"><strong>Privacy Policy</strong></a>
  &nbsp;·&nbsp;
  <a href="#features"><strong>Features</strong></a>
  &nbsp;·&nbsp;
  <a href="#tech-stack--architecture"><strong>Architecture</strong></a>
  &nbsp;·&nbsp;
  <a href="#building-from-source"><strong>Build from Source</strong></a>
</p>

</div>

---

Bikolpo (`বিকল্প`) is a calm, fast Android keyboard engineered around **offline voice input** and **seamless multilingual typing** across **Bangla (বাংলা)**, **English**, **Arabic (العربية)**, **Urdu (اردو)**, and **Hindi (हिन्दी)**. Everything you speak, type, and copy runs locally on your phone with zero cloud dictation, zero ads, and zero tracking.

## Features

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>Voice-First UX + Simultaneous Typing</h3>
      Keep your mic active while switching to the keyboard (`Keep Voice Active While Typing`), add clause marks from the Voice Punctuation Row, or select any word in a text box and speak to replace it with smart spacing.
    </td>
    <td width="50%" valign="top">
      <h3>100% Offline &amp; Zero Telemetry</h3>
      Download optional voice packs once and dictate anywhere without internet access. Microphone audio, typed words, clipboard items, and copied images never leave your device.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>On-Device Incremental Learning</h3>
      Use one-tap <strong>Pick-to-Fix</strong> word replacement in voice mode to fix misheard words fast. Your choices and 4-gram next-word predictions adapt locally, pause automatically in sensitive fields, and support encrypted-free local ZIP export/restore.
    </td>
    <td width="50%" valign="top">
      <h3>Offline Smart Punctuation (Experimental)</h3>
      Optional downloadable punctuation pack that restores commas, question marks, and sentence breaks directly on-device with zero cloud dependency and a compact ~7.7 MB APK footprint.
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>5 Languages, Native &amp; Phonetic</h3>
      Switch effortlessly via the adaptive top bar across <strong>বাংলা</strong> (Phonetic &amp; <code>ক খ গ</code>), <strong>English</strong>, <strong>العربية</strong> (28-letter base + one-tap vowel marks), <strong>اردو</strong> (Roman &amp; <code>ا ب پ</code>), and <strong>हिन्दी</strong> (Hinglish &amp; <code>क ख ग</code>).
    </td>
    <td width="50%" valign="top">
      <h3>Themes, Undo/Redo &amp; Number Row</h3>
      Choose from 8 built-in themes (including <code>Bikolpo Warm</code> and true <code>AMOLED Black</code>) or craft your own with the 3-color Custom Theme Builder. Includes top-bar 2-step <strong>Undo / Redo</strong> history, optional top <strong>Number Row</strong>, and <strong>Long-Press Symbols</strong>.
    </td>
  </tr>
</table>

## Preview

<div align="center">
<table>
  <tr>
    <td align="center" width="20%">
      <img src="docs/assets/screenshots/01-voice-first.png" alt="Voice-first offline input" width="165" /><br />
      <sub><strong>Voice-First Offline</strong></sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/assets/screenshots/02-pick-to-fix.png" alt="One-tap Pick-to-Fix correction" width="165" /><br />
      <sub><strong>One-Tap Word Fix</strong></sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/assets/screenshots/03-multilingual-typing.png" alt="5 languages and phonetic typing" width="165" /><br />
      <sub><strong>5 Languages</strong></sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/assets/screenshots/04-smart-clipboard-emoji.png" alt="Smart clipboard and emoji picker" width="165" /><br />
      <sub><strong>Clipboard &amp; Emoji</strong></sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/assets/screenshots/05-private-and-customizable.png" alt="Private on-device settings" width="165" /><br />
      <sub><strong>Private by Design</strong></sub>
    </td>
  </tr>
</table>
</div>

## Tech Stack &amp; Architecture

- **Android UI &amp; Input Service:** Kotlin, Jetpack Compose, Material 3, Android `InputMethodService` (`minSdk = 24`, `targetSdk = 36`), lazy voice lifecycle with automatic idle memory unloading, smart clipboard store, text shortcuts, and per-field Undo/Redo manager.
- **Unified Native Core (`rust-jni/`):** Rust Edition `2024` cross-compiled via `cargo-ndk` (NDK 28+) across `arm64-v8a`, `armeabi-v7a`, and `x86_64` with `0x4000` (16 KB) ELF page alignment and GNU Build-IDs—powering offline speech decoding, noise isolation, FST phonetic/English lexicons, 4-gram contextual ranking, and zero-dependency quantized smart punctuation (`libbikolpo_jni.so` only, keeping the `arm64-v8a` release APK at `~7.7 MiB`).

## Building From Source

### Prerequisites
- **JDK 17**
- **Android SDK** (`compileSdk = 36`, `minSdk = 24`, **Android NDK 28+**)
- **Rust toolchain** with Android targets (`aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`) and `cargo-ndk`

### Steps
1. Configure your local Android SDK path (and optional release keystore credentials):
   ```bash
   cp local.properties.example local.properties
   ```
2. Compile the unified Rust native library across all three Android ABIs:
   ```bash
   ./build_native.sh
   ```
3. Run the JUnit test suite and assemble the release APK or Play App Bundle:
   ```bash
   ./gradlew testDebugUnitTest assembleRelease
   ```

## Open Source &amp; Privacy

- **Privacy Policy:** [sajjad-amin.github.io/bikolpo-keyboard-android/privacy.html](https://sajjad-amin.github.io/bikolpo-keyboard-android/privacy.html)
- **Open-Source Licenses:** All third-party libraries and dataset attributions are listed inside the app under **Settings → About → Open Source Licenses**.
- **Issues &amp; Feedback:** [GitHub Issues](https://github.com/sajjad-amin/bikolpo-keyboard-android/issues)
