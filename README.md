# MeTube Mobile

A native Android client for a self-hosted [MeTube](https://github.com/alexta69/metube)
instance, built around one job: **share a link from any app and have MeTube download it**.

The PWA covers browsing, but it can't be a share target and it can't keep a download
list one tap away. This does.

## What it does

- **First-run setup** — nothing is preconfigured. The app opens on a setup screen and asks
  for the address of *your* MeTube (plus optional basic-auth credentials) before anything else.
- **Share target** — "Share → MeTube" from YouTube, YouTube Music, a browser, anywhere
  that shares `text/plain`. The link is pulled out of the share text, options are shown,
  one tap sends it.
- **Music first** — defaults to audio with cover art. Video is one chip away.
- **Separate folders** — music and video each have their own default subfolder. **Caveat:** as of
  MeTube 2026.11.14 a `folder` can only be a subfolder *inside* the server's `DOWNLOAD_DIR` — MeTube
  joins it under the download root and ignores absolute paths, so the app cannot send audio to, say,
  your real music library. The two fields pick subfolders of `DOWNLOAD_DIR`, nothing more.
- **Save to phone** — optionally copy the finished file onto the device: the app adds the job,
  waits for the server to finish, streams the file into the phone's media library (Music/ or
  Movies/ under `MeTube/`), verifies the byte count against what the server sent, and only then
  — if asked — deletes the copy on the server. An unverified transfer never deletes anything.
- **Downloads tab** — live queue with percent, speed and ETA (polling `/history`,
  1.5 s while something is running), finished library with size and age, tap-through to
  copy the source link, download the file, or pull an old item to the phone.
- **Add tab** — paste or type a URL, same options form.
- **Web UI tab** — the real MeTube UI in a WebView for subscriptions, cookies, folder
  browsing and yt-dlp overrides. Back button navigates inside the page.
- **Settings** — server URL, optional basic auth, default type/format/quality, per-type
  subfolders, name prefix, "skip the share sheet", save-to-phone defaults.
- **Update check** — asks GitHub for the latest release on launch (toggleable) and shows a
  banner plus the release notes in Settings. Nothing is downloaded silently; the button opens
  the APK or the release page.

## Server side

Nothing to change. The app talks to MeTube's own HTTP API:

| Call | Body / note |
|---|---|
| `POST /add` | `{url, download_type, quality, format, folder, custom_name_prefix, auto_start, audio_tags|codec}` — all three of `url`, `download_type`, `quality` are required |
| `GET /history` | `{done:[], queue:[], pending:[]}` |
| `POST /delete` | `{ids:[...], where:"queue"\|"done", delete_files:bool}` |
| `GET /version` | used by the Test button |

`/cancel-add` takes no body — it aborts URL resolution, not a queued item. Removing a
queued item is `/delete` with `where:"queue"`.

Files are served at `/download/<path>` (or `/audio_download/` if that directory is
configured separately).

**Folders.** `folder` in the `/add` body is resolved *relative to `DOWNLOAD_DIR`*
(`__calc_download_path` joins it under the download root); absolute paths are not honoured. As of
MeTube 2026.11.14 there is no way to write outside `DOWNLOAD_DIR`, so the app's per-type folder
settings only select subfolders within it. Getting files into a real media library needs something
on the server side that moves them after the fact.

**Deleting server files:** MeTube keys its queue/pending/completed collections by the item
*url*, so the id sent to `/delete` must be the item's `url` (the video id comes back
`requested delete for non-existent download`). It also only unlinks the file from disk when
`DELETE_FILE_ON_TRASHCAN` is `true` or `ask` on the server — the default is `false`, which
removes the history row and leaves the file. Add to the container environment:

```yaml
environment:
  - DELETE_FILE_ON_TRASHCAN=ask   # 'ask' honours the app's delete_files=true
```

## Build

```bash
# SDK + JDK 17
echo "sdk.dir=/opt/android-sdk" > local.properties
# release signing (kept out of git)
cat > keystore.properties <<EOF
storeFile=/root/keystores/metube-release.jks
storePassword=...
keyAlias=metube
keyPassword=...
EOF

gradle :app:testDebugUnitTest :app:assembleRelease
# -> app/build/outputs/apk/release/app-release.apk
```

Tests: `ShareParserTest` (URL extraction out of share text, `/add` payload shape,
`/history` parsing) and `SmokeTest` (Robolectric renders Add, the options form and
Settings, so a composition crash fails the build instead of the phone).

Fork releases are published on GitHub, and the app looks there for updates:

```
applicationId = "com.dylanmaniatakes.metube"
Updates.REPO  = "dylanmaniatakes/metube-android"
```

An application id cannot contain a hyphen, so the package is `com.dylanmaniatakes.metube`
while the repo and release artefacts say "metube-android"; the launcher label is just
"MeTube". Publishing under a different repo means changing `Updates.REPO` and cutting a
release whose `tag_name` is higher than the installed `versionName`.

## Notes

- `minSdk 29` (MediaStore `RELATIVE_PATH` / `IS_PENDING` are what make the phone copy safe),
  `targetSdk 35`, Compose Material3, dark only.
- Cleartext HTTP is allowed so a plain `http://192.168.x.x:8081` server works.
- Basic auth only kicks in when a username is set.
- "Save to phone" runs in a foreground service with a progress notification; it needs the
  POST_NOTIFICATIONS runtime grant on Android 13+ to show progress.
- Pulled files land in the public media library (`Music/MeTube`, `Movies/MeTube`,
  `Download/MeTube`), so they show up in normal music/video apps.
