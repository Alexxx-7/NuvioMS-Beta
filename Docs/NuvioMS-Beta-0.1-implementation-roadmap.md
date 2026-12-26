# NuvioMS Beta 0.1 completion roadmap

This document is the implementation contract for the requested NuvioMS experience. A checked item means code exists; it does not mean it has been device-tested.

## Current foundation

- [x] Local folder selection through Android Storage Access Framework.
- [x] Local video scan and filename parsing for movie/year and series season/episode hints.
- [x] TMDB search for local media, with user-selectable results.
- [x] Save selected TMDB result into the existing library repository.
- [x] Discover sibling SRT subtitle files and pass content URIs to the player.
- [x] Cloud library providers already present in the upstream app (TorBox and Premiumize).
- [x] ARM64-only debug packaging filter.
- [ ] Device verification of SD-card access, local playback, and external subtitles.

## Library completion

1. Keep one library entry model and source-aware identity. Saved, Cloud, Downloads, Local Media, and Telegram Shelf must not create duplicate or destructive records.
2. Local Media must retain its SAF folder grant across process restarts, group parsed series by title, then season and episode, and allow manual correction when filename parsing is uncertain.
3. TMDB matching must auto-accept only a high-confidence exact normalized title + compatible year/type match. Ambiguous or low-confidence matches remain user-selectable; never silently attach the wrong show.
4. Cloud and Downloads must remain provider-backed sources. Removing a library reference must not delete remote files unless the user explicitly invokes a separate provider deletion action.

## Telegram integration decision

The requested personal-account Telegram integration requires Telegram's client API, not a Telegram Bot API token. Use TDLib behind an Android-only adapter so common UI code does not depend on native Telegram classes.

- Do not add the existing Kotlin Multiplatform TDLib wrapper until its Kotlin/JDK requirements are compatible with this repository's toolchain.
- Isolate TDLib native binaries and build configuration in a dedicated Android module; keep the current app build working when Telegram is disabled.
- Store Telegram authorization state using Android Keystore-backed encrypted storage. Never log phone numbers, login codes, auth keys, or message contents.
- Model a source as an explicitly selected chat/channel. Fetch metadata and video-message references without downloading media.
- Persist message identity as chat ID + message ID + file identity. Removing a Nuvio entry only removes the local reference; it must never issue Telegram message deletion.
- Download only after an explicit user action. Streaming must use a bounded local cache/proxy and support cancellation; do not download entire files just to populate the shelf.
- Keep unmatched messages in a separate review queue with a manual Fix Match action.
- Match by explicit TMDB ID when available, otherwise normalized title/year/type with a confidence threshold. Episode messages must retain season and episode numbers.
- Provide disconnect and local-session-wipe controls.

## Telegram implementation phases

1. **TDLib feasibility spike:** prove Android 12 / ARM64 build, login flow, persisted authorization, and logout in an isolated module. Measure native APK size before integrating.
2. **Source index:** list chats chosen by the user and scan recent video messages with paging and incremental sync.
3. **Shelf and matching:** display matched items as library references and unmatched items in a review queue.
4. **Playback:** implement on-demand download/stream adapter, progress, retry, and cancellation.
5. **Hardening:** test offline behavior, process death, revoked access, large files, and removal semantics.

## Beta acceptance gates

- A successful CI build is necessary but not sufficient.
- APK size must be reported separately from the compressed GitHub artifact size.
- Test install, launch, SD-card folder persistence, scan, movie playback, series playback, SRT selection, and library persistence on the target Android tablet.
- Telegram is not considered implemented until the full login → selected source → message index → match review → on-demand playback flow works end to end.
- Do not label the beta complete while any required acceptance gate is unverified.
