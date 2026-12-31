# AGENTS.md

Notes for coding agents working on Recipe Plan. See `README.md` for the user-facing overview and setup.

**Keep this file up to date.** When you learn something that would have saved you time, update this file as part of
your change. Examples: a non-obvious build or environment problem and its fix, a gotcha in an API or library, or a
convention the user corrected you on. Keep entries short, put them in the matching section, and remove notes that
are no longer true.

## Read this first

- **Every push to `main` publishes the Android app to Google Play's alpha track** (job `publish-android` in
  `.github/workflows/build.yml`, after all other jobs succeed). Work on a branch and don't push to `main` unless
  asked. Its `versionCode` is the workflow's run number + 10, so moving the job to another workflow needs care.
- `settings.gradle.kts` sometimes has `include(":androidApp")` commented out locally to speed up desktop runs.
  Don't commit that.
- Never commit `shared/src/jvmMain/resources/credentials.json`, `**/tokens/StoredCredential`, `recipe-keystore.jks`
  or `local.properties` (all gitignored).

## Project layout

Kotlin Multiplatform app with Compose Multiplatform. Only two targets: Android and JVM desktop.

- `shared/` holds almost all code: UI, state, Google Sheets/Drive backend and the SqlDelight cache.
    - `commonMain` may use JVM-only libraries and `java.*` APIs (google-api-client, `Dispatchers.IO`,
      `HttpURLConnection`), because both targets are JVM.
    - `androidMain` has the Google auth (`Authz.kt`), the Glance home-screen widget and the WorkManager daily background
      sync.
      Don't change the name or package of `DailyReloadWorker`: WorkManager persists its fully qualified class name, and the
      periodic work is enqueued with `KEEP`, so existing installs would keep a request for a class that no longer exists.
      The decisions of a background sync are in `commonMain` (`states/BackgroundSync.kt`), so that they can be tested. It
      can't show Google's consent prompt, so the widget then asks the user to open the app. Other failures must throw, so
      that the worker retries instead of waiting a day.
    - `jvmMain` has the desktop OAuth flow (`backend/SheetsQuickstart.kt`).
    - `jvmTest` holds the only tests.
- `androidApp/` holds `MainActivity`: authz, the Android share intent (`ACTION_SEND` → Add screen) and a reload every 30
  s.
- `desktopApp/` holds `main.kt`. Its SQLite DB is **in-memory**. Set the spreadsheet ID with the `SHEET` env var or the
  Settings screen.

## Build and test

- `./gradlew :shared:jvmTest` runs the tests except the screenshot tests. Test classes named `*NetworkTest` use real
  websites, e.g. `InstagramExtractorNetworkTest` hits Instagram. If it fails, Instagram may have changed its markup; it
  is not necessarily a regression. `-PskipNetworkTests` skips them.
- `NavigatorTest` is a headless Compose UI test (`androidx.compose.ui.test.v2.runComposeUiTest`). Use the same setup
  for other UI behavior instead of running the desktop app, which talks to the real Google Sheet. Don't emit events with
  `runBlocking` in such a test: `emit` waits for the UI, whose thread is then blocked, so the test hangs.
- Screenshot tests are test classes named `*ScreenshotTest`. They call `assertMatchesGolden(name)`
  (`jvmTest/.../ui/ScreenshotAssertions.kt`), which compares with `shared/src/jvmTest/screenshots/<name>.png`.
    - Text renders differently on every OS, so they only run in the Docker image in `docker/screenshot-tests`,
      locally as well as on CI. `./gradlew :shared:screenshotTest` runs them there and fails if Docker isn't running.
      Never record or compare golden images outside that container; `jvmTest` skips the screenshot tests.
    - `./gradlew :shared:screenshotTest -PrecordScreenshots` records or updates the golden images. Look at the PNGs
      before committing.
    - On a mismatch, the actual image and `<name>-comparison.png` (expected, actual and a heatmap side by side) are
      in `shared/build/screenshot-failures/`. On CI, they are the `screenshot-failures` artifact.
    - Use a fixed size, `Density(1f)`, a fixed locale, a seeded `LocalRandom` and semantics actions instead of touch
      input, which leaves pressed states in the image. `AppScreenshotTest` covers every screen of the whole app in
      English and German; add a test there for a new screen.
    - The container builds a copy of the files that git doesn't ignore, with only the golden images and
      `shared/build/screenshot-failures` mounted. Changing the image (e.g. its base image digest) may change the
      rendering and require recording again.
    - In Claude Code cloud sessions, start `dockerd` first. The container can't reach the session's proxy, so build the
      image and run the `docker run` command from `DockerScreenshotTest` by hand, adding `--network host`,
      `-e JAVA_TOOL_OPTIONS` and a read-only mount of `/etc/ssl/certs/java/cacerts`.
- `./gradlew :desktopApp:hotRun --auto` (IDE run config "Desktop (hot reload)") starts the desktop app with Compose Hot
  Reload, recompiling and reloading on save, including changes in `shared`. Without `--auto`, reloads are manual.
  The app talks to the real Google Sheet.
- `.mcp.json` starts the Compose Hot Reload MCP server (`:desktopApp:hotMcpServer`). It finds the app started with
  `hotRun` through its PID file (`desktopApp/build/run/main/main.pid`). Claude Code sets
  `NoDefaultCurrentDirectoryInExePath=1` for child processes, so `cmd /c gradlew.bat` fails with "not found"; write
  `.\gradlew.bat`. The hot-reload recompiler also runs `gradlew.bat` by bare name, so before starting `hotRun` from
  an agent shell, clear the variable (`Remove-Item Env:NoDefaultCurrentDirectoryInExePath`), or reloads fail.
- `./gradlew :desktopApp:jar :androidApp:assembleDebug :shared:jvmTest :shared:screenshotTest -PskipNetworkTests`
  matches what CI (`build.yml`) runs. CI skips the network tests.
- In Claude Code cloud sessions, the build needs `dl.google.com` (Google's Maven repo) in the network allowlist;
  `maven.google.com` only redirects there.
  If Maven Central answers 404 for artifacts that exist, add Google's mirror
  `https://maven-central.storage-download.googleapis.com/maven2/` to the `pluginManagement` and
  `dependencyResolutionManagement` repositories in a temporary init script (`-I`, `beforeSettings { … }`).
  They have no Android SDK: install `platforms;android-37.1` and `build-tools;36.0.0` with `sdkmanager` outside the repo
  and set `ANDROID_HOME`. The JVM tests and the desktop app don't need it.
- Gradle retries downloads on 429 and 5xx; `gradle.properties` raises its internal retry count and backoff
  (`org.gradle.internal.network.retry.*`), as Maven Central rate-limits CI runners.
- The Android build needs a full JDK 17 (with `jlink`). If `JAVA_HOME` points to IntelliJ's bundled JBR, the
  `JdkImageTransform` step fails with "jlink executable … does not exist". Run with a regular JDK instead, e.g.
  `JAVA_HOME=~/.jdks/temurin-17.x ./gradlew …`.
- `org.gradle.isolated-projects=true` is set, and the configuration cache is on. Build-script changes must stay
  compatible
  with both. Don't disable them as a workaround.
- The build cache is on, but test tasks are never cached (`doNotCacheTests` in `build-logic/.../Conventions.kt`), so
  they run again after a clean or a branch switch.
- Shared build logic lives in the included build `build-logic`, as typed convention plugins in
  `build-logic/conventions/src/main/kotlin/de/rakhman/cooking/buildlogic/`:
    - `recipeplan.settings` (applied in `settings.gradle.kts`) sets the repositories (`FAIL_ON_PROJECT_REPOS`, so a
      module can't add its own) and loads all ecosystem plugins once, in the settings class loader.
    - `recipeplan.android-app`, `recipeplan.kmp-library` and `recipeplan.desktop-app` apply the Kotlin/Android and
      Compose plugins and the common settings. The Android SDK levels are constants in `Conventions.kt`.
    - `recipeplan.screenshot-tests` adds the screenshot test tasks, including `DockerScreenshotTest`.
- The ecosystem plugins (AGP, Kotlin, Compose, SqlDelight…) are libraries in the version catalog and dependencies of
  `build-logic/conventions`. Build scripts apply them by `id(...)` **without** a version; a version or
  `alias(libs.plugins…)` fails because the plugin is already on the classpath. To use a new Gradle plugin, add it to
  the catalog and to `build-logic/conventions/build.gradle.kts`. The `pluginManagement` repositories in
  `settings.gradle.kts` resolve those dependencies, so keep them.
- Reference other modules with `project(":shared")`; type-safe project accessors are off.
- CI caches Gradle User Home with `gradle/actions/setup-gradle` (default "enhanced" provider, free for public repos),
  which keys the cache per job. Don't go back to setup-java's `cache: gradle` or `cache-provider: basic`: they share
  one entry between all jobs, so jobs with other dependencies (e.g. Android) download them on every run.
- CI and the screenshot container pass `-Dorg.gradle.configuration-cache.read-only=true`, because their builds start
  from scratch.
- Renovate manages dependency versions in `gradle/libs.versions.toml`.
- GitHub Actions are locked in `.github/workflows/actions.lock`, which `gh actions-lock` generates (install with
  `gh extension install github/gh-actions-lock`); never edit it by hand. After changing a `uses:` in a workflow, run
  `gh actions-lock` and commit the lockfile, or the `verify-actions-lock` CI job fails. Renovate updates the lockfile
  itself, with a 7-day cooldown for actions.
- The `zizmor` CI job lints the workflows for security problems. Fix its findings, or suppress one with an inline
  `# zizmor: ignore[<audit>]` comment and a reason. Locally: `pip install zizmor`, then `zizmor .github/workflows`.
- Always fix the IDE inspections in the code you change: run the IDE's `lint_files` on every changed file before
  finishing, and fix the warnings, weak warnings included. Suppress one with `@Suppress` and a short comment only when
  the flagged code is intentional. After a dependency change, the IDE reports unresolved references until the Gradle
  project is synced; trust the Gradle compile.

## Kotlin language settings

These are set for all modules in `configureKotlinLanguage` (`build-logic/.../Conventions.kt`), with `progressiveMode`.
Write code that uses them:

- `-Xname-based-destructuring=complete`: positional destructuring uses square brackets,
  `val [plan, shop] = pair` or `for ([key, value] in map)`. Parentheses mean name-based destructuring.
- `-Xcontext-sensitive-resolution`: enum/sealed entries resolve without their qualifier where the type is known,
  e.g. `Plan` instead of `Tab.Plan`, or `Done` for `ImeAction.Done`. A bare `Recipes` is ambiguous in the UI package
  (the composable `Recipes(...)` in `RecipesScreen.kt`); write `Tab.Recipes` / `Screen.Recipes` there.
- Context parameters (`context(c: RecipeContext)`) and companion blocks (`companion { … }`) are in use.

## Architecture

- State and events use **evas** (`io.sellmair.evas`). The UI emits events (`events/Events.kt`) with
  `EvasLaunching { … emitAsync() }`.
  `launchRecipesState` in `states/RecipesState.kt` collects them, updates `RecipesState` optimistically, writes to
  Google Sheets and then calls `syncWithSheets()`.
- To react to an event in a composable, use `CollectEvents<T>` (`ui/uiUtils.kt`). To show a snackbar, emit
  `NotificationEvent`. On Android, `ErrorEvent` shows a toast; on desktop it only prints.
- Change the plan and shopping list only through `changePlanAndShop` in `RecipesState.kt`. It shows the message with
  the undo button once the change is saved, so the UI must not emit its own. `UndoTest` tests it.
- To test state changes, extend `RecipesStateTestCase`. It runs `launchRecipesState` with `FakeSheets`, a fake Sheets API
  that keeps the cells in memory. `withServer` (`LocalServer.kt`) serves web pages to tests.
- Google services are passed around as `Deferred<GoogleServices>` (`backend/Sheets.kt`), which holds both `sheets` and
  `drive`.
- Navigation uses **Navigation 3** (`org.jetbrains.androidx.navigation3`), in `navigation/`:
    - Destinations are the `@Serializable` sealed `Screen` keys. Keys hold IDs, not objects (e.g. `Add.editingRecipeId`).
    - `Navigator` keeps one back stack per bottom-bar `Tab`, so each tab's root screen keeps its state. Leaving a tab
      returns it to its root, so screens like Add don't reappear later. The Plan stack is always shown below the
      current one. In composables, get it from `LocalNavigator.current` and call `navigate`, `selectTab` or
      `goBack`. Use `rememberSaveable` for screen state that should survive navigating away and back.
    - To ask before leaving a screen, use `InterceptBack`. It covers the system's back gesture and the top bar's back
      button, but not the bottom bar, so hide that on such screens (see `App.kt`).
    - Code outside the UI sets the `NavigationRequest` state instead; `App` performs it.
    - `androidApp` doesn't depend on Navigation 3 and can't reference `Screen`. Add a helper in `shared` instead
      (e.g. `States.requestAddSharedText`).
- Reloading by hand (`ui/Reload.kt`) is pull-to-refresh on Android and a button in the top bar on desktop. JVM tests
  see the desktop version; provide `LocalPullToRefreshSupported` to test the Android one.
- Recipe photos (`photos/`, `ui/RecipePhoto.kt`) come from the `og:image` of the recipe's page. Each device downloads
  them when they are shown and keeps scaled-down copies. Don't store photo URLs in the Sheet: Instagram's expire after
  a few days, and it answers 429 after a few quick requests. Tests show no photos unless they provide
  `LocalRecipePhotos`.
- With the `drive.file` scope, the app can only read the content of Docs it created for the current user, not of those
  the Sheet's other users created. So the photo in a Doc is only readable for its creator; for others, the Doc's
  `sourceUrl` property (readable with `drive.metadata.readonly`) leads to the Instagram post.
- Drive keeps `data:` images when it converts HTML to a Doc. Exporting a Doc as `application/zip` returns its HTML and
  images.
- Swipeable items in a scrolling list use `ListItemSwipeToDismissBox` (`ui/RecipesScreen.kt`), not a plain
  `SwipeToDismissBox`. Compose chooses swipe or scroll from the first touch slop of movement, so a drag that starts
  flat swipes the item. The wrapper triples the swipe's touch slop via `LocalViewConfiguration`.
- UI strings live in `shared/src/commonMain/composeResources/values/strings.xml` **and** `values-de/strings.xml`.
  Always add both English and German.

### Google Sheet data model (`repositories/SheetsRepository.kt`)

- In the sheet `Rezepte`, one row is one recipe, and the **recipe ID is the 1-based row number**.
    - Columns: A title, B URL, C `deleted` marker (rows are soft-deleted, never removed), D cooked counter,
      E tags separated by `;`.
- In the sheet `Plan`, `A1` holds the comma-separated recipe IDs on the plan, and `A2` holds those on the shopping list.

### Google auth and scopes

- The scopes are defined once in `GOOGLE_SCOPES` (`backend/Sheets.kt`): `spreadsheets`, `drive.file` and
  `drive.metadata.readonly`. `drive.metadata.readonly` is a restricted scope; it is needed to read the Sheet's
  sharing settings.
- A new scope or API also has to be enabled in the Google Cloud project, and the scope added to the OAuth consent
  screen.
  Otherwise calls fail with `403 SERVICE_DISABLED` / `accessNotConfigured`. That is the user's action in the Cloud
  Console.
- On desktop, the stored token is keyed by a hash of the scope set, so changing scopes forces a new browser consent.
  On Android, the authorization flow asks for consent again by itself.

## Instagram → Google Doc (`backend/InstagramExtractor.kt`, `backend/GoogleDocsExporter.kt`)

- Instagram serves normal browsers only a JS shell without the caption. With the link-preview User-Agent
  `facebookexternalhit/1.1`, the full caption is in `og:description`/`description`/`og:title`, wrapped in boilerplate
  like `62K likes, 443 comments - user on DATE: "…".`
- Share links (`instagram.com/share/<code>`, also `/share/reel/<code>`) don't contain the post's shortcode.
  `resolveInstagramShareUrl` follows their redirects (`/share/X` → `/share/X/` → `/reel/<shortcode>/`); this works
  with the link-preview User-Agent, while a browser User-Agent gets a 200 error page.
- Post pages also embed **captions of the author's other posts** in JSON. Sources are therefore tried by priority
  (meta → JSON-LD → embedded JSON filtered by shortcode → embed-page DOM) instead of picking the longest candidate
  overall.
- The Doc is created by uploading HTML with mime type `application/vnd.google-apps.document`; Drive converts it, so
  the Docs API is not needed. Its permissions are then copied from the spreadsheet.
- Only users who may share a file can list its permissions (viewers, commenters and, if the owner disabled it, editors
  get 403 `insufficientFilePermissions`). The file's `owners` are visible to everyone with access, so in that case the
  Doc is only shared with the spreadsheet's owner.
- `GoogleDocsExporterTest` fakes the Drive API with `MockHttpTransport` (included in `google-http-client`), answering
  per method and path. Use the same approach to test other Drive or Sheets code without network or credentials.
