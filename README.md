# Stemme

Local, offline live transcription for **Norwegian and English** on Android, with
word/sentence translation between the two languages, paragraph auto-formatting,
and document export.

## Features

- **Live transcription, fully on-device** using whisper.cpp (multilingual Whisper
  models) compiled with the Android NDK. Audio never leaves the phone.
- **Selectable speech model** (overflow menu): Tiny (75 MB, fastest),
  Base (142 MB, balanced) and Small (466 MB, default, most accurate).
  The model downloads once, then everything is offline. Measured on a
  Norwegian test video: Small 27.8% WER, Base 42.4% WER.
- **Language switch** (Norsk / English) with a simple energy-based voice
  activity detector that cuts speech into utterances.
- **Tap-to-translate**: select any word or sentence in the transcript and pick
  *Translate / Oversett* from the selection toolbar. Norwegian ⇄ English via
  ML Kit on-device translation (downloads its model once, then offline).
- **Automatic paragraphs**: a blank line is inserted whenever the pause between
  two utterances is 2 seconds or longer.
- **Save to a document**: exports the transcript as a `.txt` file through the
  system file picker (date-stamped filename).
- **Minimal UI**: language toggle on top, transcript card in the middle, and a
  big red record button at the bottom (pulsing ring while recording).

## Architecture

| Layer | File |
|---|---|
| Microphone + VAD + utterance segmentation | `audio/AudioCapture.kt` |
| whisper.cpp JNI bridge (C++) | `cpp/whisper_jni.cpp`, `asr/WhisperEngine.kt` |
| Model download-once manager | `asr/ModelManager.kt` |
| Orchestration (capture → whisper → text) | `asr/Transcriber.kt` |
| Paragraph logic (unit-tested) | `util/ParagraphFormatter.kt` |
| On-device translation | `translate/WordTranslator.kt` |
| UI | `MainActivity.kt`, `res/layout/activity_main.xml` |

## Build

Requires JDK 17, Android SDK 35, NDK 27.2 and CMake 3.22 (the SDK/NDK live in
`~/android-dev/sdk` on this machine; `local.properties` points there).

```bash
./gradlew assembleDebug          # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # paragraph-formatting unit tests
./gradlew installDebug          # install on a connected device / emulator
```

On-device tests (need a running emulator/device; the whisper test also needs
`files/models/ggml-base.bin` and two 16 kHz WAV files in the app's files dir):

```bash
./gradlew connectedDebugAndroidTest
```

## First run

The speech model (~142 MB) is downloaded once on first use and stored in the
app's private files directory; after that everything works offline.

## Notes

- ABIs: `arm64-v8a` (phones) and `x86_64` (emulator).
- Whisper runs on 2–4 CPU threads; the model is deliberately the compact
  multilingual `base` variant to stay light on a phone.
