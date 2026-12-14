# Mira AI Assistant (Android)

Interactive 3D VRM AI companion and voice-controlled Android assistant built with Kotlin, Jetpack Compose, Three.js (`@pixiv/three-vrm`), Gemini API, Accessibility automation, and a draggable Floating Orb.

## Building & Downloading APK via GitHub Actions

1. Push this project to your GitHub repository (`main` or `master` branch).
2. Open the **Actions** tab in your GitHub repository.
3. Click the **Build Mira APK** workflow (it runs automatically on push, or click **Run workflow**).
4. Once the build finishes, scroll to **Artifacts** at the bottom of the workflow run and download **Mira-debug-apk** (contains `app-debug.apk`).

## First-Time Setup on Phone

1. Install and open **Mira**.
2. Paste your **Gemini API Key** (or tap **অ্যাপ থেকেই API Key তৈরি করুন** to open Google AI Studio and create one).
3. Grant Microphone, Camera, Display over other apps (Floating Orb), and Accessibility (`Mira Device Agent`) permissions.
4. Load your `.vrm` 3D character from your phone's `Downloads` folder via the upload button on the main stage or in **Settings**.
