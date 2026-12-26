# TLT — In-App Gemini Canvas Browser

TLT is now a self-contained **in-app WebView browser** that opens the shared Gemini Canvas
tool directly inside the app:

**https://share.gemini.google/0PQ1ForQxfD7**

It does not open Chrome, Chrome Custom Tabs, the Gemini app, or any external browser.

## How it works

- The app opens on a **Home screen** with an **Open Tool** button.
- Tapping **Open Tool** opens the in-app browser (Android `WebView`) and loads the shared
  Canvas URL. The canvas is not preloaded on the Home screen.
- **Home** in the bottom browser bar or system Back (at the first page) returns to the
  Home screen. The WebView stays alive underneath, so tapping **Open Tool** again resumes
  the same page instead of reloading it.
- **Browser controls are at the bottom:** Home, Back, Forward, Downloads and Reload/Stop,
  with a thin loading progress line above them. No URL/link text is displayed.
- **Download flow:** clicking a download in the page opens a rename dialog showing the
  detected file type/size, an editable **File name** field and the destination
  **Internal storage/Download/TLT**. Confirming saves the file and adds it to the
  Chrome-style **Downloads** page (opened from the Download icon in the bottom bar).
  The Downloads page lists each file with its type icon, name, size/status and full
  storage path, with an overflow menu for **Open**, **Share** and **Remove**. History
  (up to 100 entries) persists across restarts.
- **Not signed in:** Google's login page opens inside the same WebView; after signing in
  you continue to the Canvas tool.
- **Already signed in:** WebView cookies persist across app restarts, so the Canvas loads
  directly on later launches.
- `<input type="file" multiple>` in the TLT canvas page is wired to Android's document
  picker through `WebChromeClient.onShowFileChooser` using
  `ActivityResultContracts.OpenMultipleDocuments` (direct DocumentsUI, no chooser hop).
- **Download support (including sandboxed frames):** the download hook is registered
  with `WebViewCompat.addDocumentStartJavaScript(..., setOf("*"))` so it runs in **every
  frame before page scripts** (Gemini Canvas runs the TLT tool in a sandboxed
  null-origin iframe, which a top-frame-only script cannot reach). Each frame wraps
  `URL.createObjectURL`/`revokeObjectURL` to keep Blob objects, relays new Blobs up to the
  top frame with `postMessage`, and intercepts `<a download href="blob:...">` clicks
  (`HTMLAnchorElement.prototype.click` + capture listener). The top frame reads the
  relayed Blob with FileReader (no `fetch`, so CSP cannot block it) and calls the native
  `TltDownloader.saveBase64` bridge. A hidden sandboxed-iframe fetch is the last-resort
  fallback. Files are saved to **Downloads/TLT** through MediaStore on Android 10+ (no
  storage permission), with a fallback to the app's external Downloads folder if
  MediaStore fails, or that folder on Android 8–9. HTTP(S) downloads use DownloadManager.
  A toast reports success/failure.
- **Returning from the photo/document picker without reloading:** WebView history/state is
  saved on `ON_PAUSE` into the Activity saved-instance state and restored with
  `WebView.restoreState` if Android recreates the Activity. The application also requests
  `largeHeap` to reduce low-memory kills while the picker is open.

## WebView setup

- JavaScript, DOM storage, zoom, wide viewport and third-party cookies enabled; cookies
  persisted in the app's WebView cookie store.
- `setSupportMultipleWindows(false)` keeps login redirects and links in the same WebView.
- HTTP/HTTPS links stay in the app. External-app schemes (`intent://`, Play Store, etc.)
  are blocked only on the top-level frame. Subframes are never intercepted: Gemini
  Canvas renders the shared app in an iframe that may use `about:blank`, `blob:` or
  `data:` URLs, and blocking those caused the blank white canvas.
- The WebView user agent strips the `; wv` and `Version/4.0` markers so sites see a
  Chrome-compatible agent while keeping the device's real WebView Chrome version.
- Cleartext HTTP is not allowed (`usesCleartextTraffic=false`,
  `MIXED_CONTENT_NEVER_ALLOW`).
- Rotation does not recreate the WebView (`configChanges` in the manifest).
- The old browser-launcher screen and Custom Tabs code were removed.

## Important limitations

- **Google sign-in inside WebView:** Google may block account sign-in from embedded
  WebViews on some accounts or devices ("This browser or app may not be secure"). That is
  a Google-side policy the app cannot override. If that happens, the shared link works in
  Chrome as a fallback.
- **Downloads:** Blob/data downloads from the TLT canvas page are saved to `Downloads/TLT`.
  Files are saved with their original name (sanitized); check the toast for the result.
- **Share link:** the URL is owned by Google/Gemini. If it changes or expires, update
  `GeminiCanvasBrowser.CANVAS_URL` and its unit test.
- **Aggressive background killing:** if Developer options → "Don't keep activities" is
  enabled (or the phone kills the app process while DocumentsUI is open), the page must
  reinitialize after returning; disable that developer option for the best experience.

## Project layout

```
TLT/
├── TLT.html                          # Original HTML canvas source (unchanged)
├── app/src/main/java/com/tlt/translator/
│   ├── MainActivity.kt               # Hosts the in-app browser screen
│   ├── browser/GeminiCanvasBrowser.kt # Canvas URL + WebView-compatible user agent
│   ├── ui/HomeScreen.kt               # Home screen with the Open Tool button
│   ├── ui/GeminiCanvasBrowserScreen.kt # WebView, bottom controls, file chooser, download hook
│   ├── ui/DownloadController.kt       # Pending download, rename/save, persisted list, open/share/remove
│   ├── ui/DownloadDialog.kt           # Rename + storage path dialog
│   ├── ui/DownloadsScreen.kt          # Chrome-style Downloads list page
│   ├── browser/DownloadSaver.kt       # MediaStore / app-folder saving + FileProvider URIs
│   ├── browser/DownloadBridge.kt      # window.TltDownloader JS bridge
│   ├── browser/DOWNLOAD_HOOK_JS.kt    # All-frame Blob relay + click hook
│   └── ui/theme/                     # StitchX dynamic colour theme + Google Sans Flex
├── app/src/test/...                  # URL + user-agent tests
└── legacy/translator-app/            # Archived old in-app API translator (not compiled)
```

## Build

Requirements: JDK 17+ (built with JDK 21), Android SDK platform 37.2, build-tools 37.0.0,
Gradle 9.9.1 (wrapper included).

```bash
cd AndroidProjects/TLT

# Unit tests + debug APK
./gradlew :app:testDebugUnitTest :app:assembleDebug

# Lint
./gradlew :app:lintDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`

Release builds are only produced when explicitly requested:
`./gradlew :app:assembleRelease` → `app/build/outputs/apk/release/app-release-unsigned.apk`
(unsigned; sign with your own keystore before distribution).

## Verification status

- `:app:testDebugUnitTest` — **8 tests, 0 failures** (shared Canvas URL, WebView
  user-agent compatibility, iframe scheme allow-list, external-scheme blocking, trusted
  download hosts, download filename sanitization, Blob-hook capture/escaping, file-size
  formatting).
- `:app:lintDebug` — **0 errors**, 2 informational warnings (newer Gradle wrapper, newer
  androidx.webkit available).
- `:app:assembleDebug` — succeeds; debug APK verified with the Android debug certificate.
- `:app:assembleRelease` — built on request; `app-release-signed.apk` is signed with the local debug key for direct installation, `app-release-unsigned.apk` is the unsigned R8 build. Use your own private keystore for distribution.
- No emulator or `adb` device was attached, so on-device WebView login/file-picker testing
  was not possible here.

## Permissions & privacy

- `INTERNET` permission only (needed by the in-app WebView browser).
- No storage permission; file uploads use the system document picker.
- No Gemini API key, no backend, no account data collected by the app. Google sign-in and
  cookies stay in this app's WebView.

## Credits

- UI theme follows the StitchX app in this workspace (dynamic colour, Google Sans Flex
  Rounded variable font).
- `TLT.html` is preserved as the original canvas source.
