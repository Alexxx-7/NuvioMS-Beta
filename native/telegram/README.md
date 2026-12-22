# Telegram TDLib Android runtime

This directory contains the reproducible build entry point for the Android-only Telegram personal-account engine.

- Upstream: https://github.com/tdlib/td
- Pinned upstream commit: `efc8bd090f5e26358dab9019714202c79ce5723e`
- Interface: official TDLib Java/JNI binding
- ABI: `arm64-v8a` only
- Native minimum API: 24 (matches the app's Android minSdk)
- C++ runtime: shared, to avoid bundling a second C++ runtime where possible

The workflow builds TDLib from its official Android Docker builder and verifies that both the JNI library and Java binding are present before publishing an Actions artifact. A successful runtime workflow now triggers a second APK build that stages the generated Java sources and ARM64 native libraries into the Android source set.

This artifact is the engine build only. It is not yet wired into the app's login, chat indexing, media streaming, download, or library UI. Those app features must be implemented against the verified native API and then tested in the APK build; this folder intentionally does not contain fake UI or placeholder authentication.
