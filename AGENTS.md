# AGENTS.md

## Goal
A fully open source, fully local Android app that counts objects in a photo, such as a stack of pipes, a group of people or a tray of pills.

## Principles
- Maintainability, modularity and best practices come first. Code is not cheap.
- Deep modules: simple interfaces hiding substantial functionality. Avoid many shallow modules. Design interfaces before implementations.
- Use one consistent domain vocabulary across code, tests and docs.
- Choose languages, tools and libraries by current industry standard: widely adopted, maintained, well documented.
- Challenge me when my requests or technical decisions are suboptimal. Propose the better option before implementing.
- Before non-trivial features, ask questions until requirements are unambiguous.

## Workflow
- Small, verifiable steps. Never outrun the feedback loop.
- TDD: failing test, make it pass, refactor. Test behavior via module interfaces, not internals.
- Test what matters, not every line. Few, meaningful tests keep development fast.
- Once the stack is chosen, add a "Stack & Commands" section to this file (languages, frameworks, exact test/lint/build commands) and keep it current.
- Once the stack is chosen, set up pre-commit hooks for formatter, linter, type checks and tests. Never bypass them.
- Commit and push autonomously after each meaningful green step. Use Conventional Commits.
- Research notes go to `research/<YYYY-MM-DD>-<slug>.md` in the main checkout (gitignored): what was tried and what came of it.

## Stack & Commands
### App (`android/`)
Kotlin, Jetpack Compose, ONNX Runtime Android, built with Gradle (Kotlin DSL, version catalog in `gradle/libs.versions.toml`); no Android Studio needed. Formatting with Spotless (ktfmt, kotlinlang style). The app bundles the GeCo2 model exported by `model/export.py` (`geco2-int8.onnx`, not committed). Builds download it from the `model-v<N>` GitHub release, checked against a SHA-256 in `app/build.gradle.kts`, so anyone (like F-Droid) can build without the export; debug builds take a local export in `model/data/` first, release builds only with `-PlocalModel` (for judging a new export; never publish such a build, as F-Droid could not reproduce it). It sits uncompressed in the APK and is mapped from there, so the phone holds it once. After a new export, publish it as the next release (`gh release create model-v<N> --latest=false model/data/geco2-int8.onnx`, so the latest release stays the app's) and update URL and checksum. `counting/` is the counting module (`ObjectCounter`, mirroring `model/counter.py`); the rest is UI. A little native code in `app/src/main/cpp` (CMake) tunes the native heap for the model; it builds with the NDK pinned in `app/build.gradle.kts`, without debug info, so builds stay reproducible (F-Droid's build recipe must name the same NDK). The app comes in two flavors of the dimension `store`: `foss` for GitHub and F-Droid, open source only, and `play` for Play, which adds Google's proprietary in-app review library (F-Droid's recipe builds `foss` and must keep that library out of its scan). What differs lives in `src/foss/` and `src/play/` under the same names (`StoreReview.kt`); everything else, tests included, is shared in `src/main/`. `ReviewPrompt` asks for a review once, as the user leaves their 50th count; whether the sheet shows is up to Play, and it only does for installs from Play (test it on the internal test track). Release builds are signed with the app signing key from `.env` (`.env.example`), unsigned without it. It signs what users install, on every channel: F-Droid ships it via reproducible builds, Play holds a copy and has it registered as the upload key too. Crashes (Java, native, not responding, killed for lack of memory in the foreground) are reported by the users themselves: on the next start the app offers to mail us a report (`Diagnostics`: device, how the app ended, stack trace, and its log, which it keeps in a file as Android hardly lets apps read their past log), and the about page shares one anytime. R8 obfuscates release stack traces: attach the APK as `howmany.apk` (the README's GitHub badge downloads the latest release's `howmany.apk`) and `app/build/outputs/mapping/fossRelease/mapping.txt` to every app release on GitHub (Play gets its own with the bundle) and read reports with `retrace mapping.txt report.txt` from the SDK's cmdline-tools. The about page lists the licenses of all bundled works: AboutLibraries collects the Gradle dependencies; works bundled otherwise (model, font) need an entry in `android/config/libraries/` and `android/config/licenses/`.

Run from `android/` (JDK 21, Android SDK in `local.properties`, phone with USB debugging attached):
- Build and install: `./gradlew installFossDebug` (`installPlayDebug` for Play's flavor, likewise below)
- Build and install the release build (for judging performance): `./gradlew installFossRelease`
- Release APK for GitHub and F-Droid, signed with the app signing key: `./gradlew assembleFossRelease` (`app/build/outputs/apk/foss/release/app-foss-release.apk`)
- Release bundle for Play: `./gradlew bundlePlayRelease`
- Unit tests: `./gradlew testFossDebugUnitTest`
- Device tests (count two benchmark images on the phone and log timings, check the app stays offline and that a report holds its log; `adb logcat -s ObjectCounterTest`): `./gradlew connectedFossDebugAndroidTest`
- Crash on purpose to check the crash report (debug build, app open; on the next start it offers a report): Java `adb shell am crash run.moritz.howmany`, native `adb shell run-as run.moritz.howmany kill -SEGV $(adb shell pidof run.moritz.howmany)`, not responding `adb shell run-as run.moritz.howmany kill -STOP $(adb shell pidof run.moritz.howmany)`, then tap the app until Android offers to close it. Closing the app from the recents must not offer one.
- Lint: `./gradlew lintFossDebug lintPlayDebug`
- Format: `./gradlew spotlessApply`

### Model (`model/`)
Python 3.12+, managed with uv. Everything about the counting model: exporting it for the app, a Python reference counter, and a benchmark of how far its counts are off.

- `export.py` exports GeCo2 (few-shot counting, MIT license) to ONNX and quantizes it to int8. GeCo2 needs its own environment, so this runs on Modal (log in once with `uv run modal setup`) and writes `data/geco2-*.onnx`. It then optimizes the int8 graph locally, and app and `counter.py` load that as it is: the model fits the ONNX Runtime that wrote it, so update the lockfile and `libs.versions.toml` together, then export again.
- `counter.py` counts with the exported model exactly as the app does (`count(image_path, exemplars) -> int`). Keep the two in sync.
- `benchmark.py` runs the counter on a fixed random sample of 100 FSC-147 test images (`manifest.csv`, images downloaded on demand into `data/`, gitignored, not redistributed), or with `--photos` on our own photos. Exemplars are boxes around instances of the object to count; by default the counter gets one, as the user marks one in the app (`--exemplars 3` for FSC-147's few-shot setting). Results go to `results/<fsc147|photos>-<N>-exemplar.csv` and `.summary.json`, and are committed, except those on our own photos (gitignored).

Our own photos are a second benchmark of real phone photos (`photos.py`). Each photo is labelled like FSC-147: a category (English, plural), three exemplar boxes and a point per object, which gives the true count. Labels are `model/photos/<name>.json` (committed); the photos stay local in `model/data/photos/` (originals live in Google Drive). New photos arrive as Google Drive exports `~/Downloads/howmany-training-*.zip`; "new photos in Downloads" means: ingest all of them (idempotent, already ingested photos are skipped by hash), suggest a category for each new photo from its (German) name and content, then show the status. Other photos in `~/Downloads` are unrelated.

Labelling conventions: count the category, not the exemplars' look (a red cap as exemplar means all caps, a green tomato means all tomatoes), as in FSC-147. Exclude a photo only if careful people would disagree on its true count, never because the model struggles with it.

Run from `model/`:
- Export the model for the app: `uv run modal run export.py`
- Run the benchmark: `uv run benchmark.py` (`--exemplars 3` for three exemplars, `--photos` for our completely labelled photos)
- Ingest new photos: `uv run photos.py ingest ~/Downloads/howmany-training-*.zip`
- What is left to label: `uv run photos.py status`
- Label photos in the browser: `uv run label.py`
- Rebuild the manifest: `uv run build_manifest.py --size 100 --seed 0 --split test`
- Tests: `uv run pytest`
- Lint/format: `uv run ruff check . && uv run ruff format .`
- Type check: `uv run mypy`
- Pre-commit hooks (once per clone, from repo root): `uv run --project model pre-commit install`

### Store listing (`fastlane/`)
`fastlane/metadata/android/` is the store listing in fastlane's layout, which F-Droid reads from the repo (and `fastlane supply` could upload to Play). `fastlane/graphics/build.sh` builds its graphics, the phone screenshots and the feature graphic, from app screenshots in `fastlane/graphics/` (status bar cut off, resized to 1206x2622): frameit puts them in an iPhone frame with captions from `title.strings`, ImageMagick turns them into what Play takes (9:16, no alpha). Needs fastlane (`gem install --user-install fastlane`, frames via `fastlane frameit download_frames`), ImageMagick and uv.

- Build the store graphics: `fastlane/graphics/build.sh`

## Conventions
- Code, identifiers, comments, strings and commit messages in English. User-facing text lives in localization resources, never hardcoded.
- Every language the app knows translates every string (`TranslationsTest`, run by the pre-commit hook). A string that rightly reads the same as in English goes into its `sameAsDefault`.
- Changing what a string means gives it a new name, so `TranslationsTest` asks for new translations. Fixes that keep the meaning keep the name.
- Fail loudly: handle errors or propagate them with context, never swallow them.
- Logging via the ecosystem's standard logging library, with levels. No print debugging. Never log secrets.
- A CLI's report (like `run.py`'s summary or `photos.py status`) is its output: print it to stdout. Logging is for diagnostics.
- Few dependencies, each justified. Commit lockfiles.
- Secrets only in `.env` at project root (gitignored). Once there are any, keep `.env.example` with keys, no values.
- License: MIT.
