<div align="center">

<img src="docs/icon.png" width="120" alt="Axora"/>

# Axora

**AI images and chat, generated on your phone — on free tiers of Groq and Cloudflare Workers AI**

[![Android CI](https://github.com/denvisss/AxoraAI/actions/workflows/android.yml/badge.svg?style=for-the-badge)](https://github.com/denvisss/AxoraAI/actions/workflows/android.yml)
[![Release](https://img.shields.io/github/v/release/denvisss/AxoraAI?style=for-the-badge&label=Release&color=2ea44f)](https://github.com/denvisss/AxoraAI/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=for-the-badge)](LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/about/versions/oreo)

[**English**](README.md) · [Русский](README.ru.md)

<img src="docs/screenshots/image-en.png" width="24%" alt="Image tab"/>
<img src="docs/screenshots/personas-en.png" width="24%" alt="Personas"/>
<img src="docs/screenshots/connect-en.png" width="24%" alt="Connect services"/>

</div>

---

Axora turns a text prompt into an image or an answer — no subscription, no account in the app, no cloud of its own. Generation runs on the free tiers of **Groq** (chat) and **Cloudflare Workers AI** (images): both need only a free registration and issue their own API keys. The keys stay encrypted on your device, and prompts go straight to the provider you chose.

> Independent open-source project. Not affiliated with Groq or Cloudflare — the services only provide compute APIs and keys.

## ✨ Features

| | |
|---|---|
| 🎨 **Image generation** | Four FLUX models, four aspect ratios up to 1536×864, six art styles, instruction-based editing of your own photo |
| 💬 **Chat** | Three text models, token-by-token streaming, Markdown rendering, seven assistant personas |
| 🪄 **Prompt tools** | One-tap "improve prompt", automatic Russian → English translation, reusable templates |
| 🖼 **Results** | Full-screen viewer with zoom, gallery of everything generated, save, share, export |

<details>
<summary><b>Full feature list</b></summary>

### Image generation
- **Models:** FLUX.2 Klein 9B / 4B, FLUX.2 Dev, FLUX.1 Schnell — selectable right in the chat. Schnell renders its own fixed size and cannot edit by reference.
- **Formats:** 1:1, 3:4, 4:3, 16:9 — up to 1536×864.
- **Styles:** photo, anime, 3D render, watercolor, cyberpunk, minimal — the English style suffix is appended after translation, so Russian prompts work too.
- **Editing by reference:** attach a photo and describe the change; the source is downscaled on-device and sent as a reference image. Presets "Similar" and "Style" cover the common cases.

### Chat
- **Models:** GPT-OSS 120B (smartest), GPT-OSS 20B (fastest), Qwen 3.8 27B (also understands images).
- **Personas:** General, Translator, Editor, Developer, Teacher, Critic — plus a custom system prompt of your own. The choice persists between launches.
- **Vision:** attach an image to a chat message and ask about it.
- **Prompt enhancement:** the sparkle button rewrites a short idea into a detailed English prompt, with an Undo action.

### Everything around it
- **History:** separate streams per tab, stored in Room, with full-text search across all of them.
- **Templates:** reusable prompts with `[placeholders]`, filled in through a dialog.
- **Voice input:** hold to talk, release to send (`SpeechRecognizer`); with TalkBack the microphone acts as a toggle.
- **Viewer & gallery:** swipe through all images, zoom up to 5×, save or share without leaving the screen.
- **Export:** share a conversation as text, Markdown or PDF (images embedded, errors excluded).
- **Backup:** export history, templates and settings to JSON; import on another device.
- **Proxy:** optional SOCKS5/SOCKS4/HTTP for all traffic, plus a built-in free proxy list with automatic ping checks.
- **Connection check:** one tap tells you whether a key works, is revoked, is region-blocked, or whether the network is down.
- **Look & feel:** Material 3, light / dark / system, Material You colors, AMOLED black.
- **Language:** Russian by default, English in settings — independent of the system locale.
- **Updates:** background check once a day, APK download with SHA-256 verification, "What's new" after each update.
- **Statistics:** images and messages generated today, in a week, in total.

</details>

## 🚀 Quick start

1. **Get a Groq key** — [console.groq.com/keys](https://console.groq.com/keys) → *Create key*.
2. **Get Cloudflare credentials** — [sign up](https://dash.cloudflare.com/sign-up) → **Workers AI → Use REST API** → copy the **Account ID**, then [create a token](https://dash.cloudflare.com/profile/api-tokens) from the *Workers AI* template.
3. **Paste them in the app** — Settings → **Connect services** → tap **Check** and make sure both cards say *Works*.

That's it — no build, no server, no card. Install the APK from [Releases](https://github.com/denvisss/AxoraAI/releases/latest).

## 🧠 Models & free limits

| Task | Models | Provider | Free tier |
|---|---|---|---|
| Image | `flux-2-klein-9b`, `flux-2-klein-4b`, `flux-2-dev`, `flux-1-schnell` | Cloudflare Workers AI | 10,000 Neurons/day (shared) |
| Chat | `gpt-oss-120b`, `gpt-oss-20b`, `qwen3.8-27b` | Groq | ≈ 1,000 messages/day |
| Fallback | `gpt-oss-*`, `qwen3.8-27b`, `llama-3.3-70b` | Cloudflare Workers AI | same Neurons pool |

Limits reset daily (Cloudflare at 00:00 UTC). The app checks the live model catalogue on the provider side and falls back to the static list when the network or keys are unavailable.

## 🛠 Tech stack

| | |
|---|---|
| **UI** | Jetpack Compose, Material 3, Material You, AMOLED theme |
| **Architecture** | MVVM, single `ChatUiState`, manual DI via `NetworkModule` |
| **Storage** | Room 2.8 with FTS4 search, versioned migrations, encrypted prefs for keys |
| **Network** | Retrofit 3 + OkHttp 5, SSE streaming with delta throttling, dynamic proxy selector |
| **Images** | Coil 3, on-device downscaling before upload |
| **SDK** | `minSdk 26`, `targetSdk 37`, Kotlin 2.2 |

<details>
<summary><b>Project structure</b></summary>

```
app/src/main/java/com/axora/app/
├── data/
│   ├── local/          Room database, DAO, entities, FTS
│   ├── network/        Cloudflare/Groq APIs, SSE stream, request factories, connection check
│   └── repository/     chat, settings, media, templates, updates
├── domain/model/       ChatMessage, Persona, ImageModel, ImageStyle, formats
├── ui/
│   ├── ChatScreen      chat, input, voice, viewer, export
│   ├── GalleryScreen   grid of everything generated
│   ├── components/     bubbles, pickers, Markdown renderer, image viewer
│   ├── settings/       main, connection, proxy, shared components
│   └── viewmodel/      chat, settings, templates, error mapper
└── util/               image specs, export, media saver, prompt cleaner
```

</details>

## 🧰 Build & test

```bash
./gradlew assembleDebug         # debug APK
./gradlew assembleRelease       # R8 + resource shrinking
./gradlew testDebugUnitTest     # 129 unit tests
./gradlew lintDebug             # Android lint
```

Requires JDK 17+ and Android SDK 37 (`local.properties` with `sdk.dir`, not committed). CI runs build, tests and lint on every push and pull request.

<details>
<summary><b>Test coverage</b></summary>

Domain models (`Persona`, `ImageStyle`, `ImageModel` capabilities, `TextModel` provider ids), `ImageSpec`, `ImageRequestFactory` (per-model multipart fields), network services with a fake OkHttp interceptor (`CloudflareApiService`, `TextApiService`, `TranslationClient`, `ModelCatalogClient`, `ConnectionCheckClient`), `ApiErrors`, `GenerationErrorMapper` (message + retry policy), `PromptCleaner`, and `ChatViewModel` against a fake repository (generation, errors, cancellation, regeneration, text context).

</details>

## 🔐 Key security

- Keys live in `EncryptedSharedPreferences` (AES-256-GCM/SIV) and are excluded from backups.
- They are only sent in the `Authorization: Bearer …` header, which is redacted in logs.
- No keys in source, resources or build files — the repository contains test placeholders only.
- Your prompts go only to the provider you configured; the app has no backend of its own.

## 📄 License & attribution

**MIT** — see [LICENSE](LICENSE). Any redistribution, fork or inclusion of the code into third-party products must preserve the copyright notice and credit the author and the original project:

- **Author:** denvisss
- **Original project:** Axora ([AxoraAI](https://github.com/denvisss/AxoraAI))

Attribution is duplicated in the app: Settings → About.

## 💛 Support

If Axora is useful to you: **Settings → About → Support the author** — or just leave a ⭐ on the repository and tell me what to add next.

---

<sub>Axora is not legally or organizationally affiliated with Groq or Cloudflare. Names and trademarks belong to their respective owners; interaction is limited to the services' public APIs.</sub>
