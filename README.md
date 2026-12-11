# MeTube Mobile

A native Android client for a self-hosted [MeTube](https://github.com/alexta69/metube)
instance, built around one job: **share a link from any app and have MeTube download it**.

The PWA covers browsing, but it can't be a share target and it can't keep a download
list one tap away. This does.

## What it does

- **Share target** — "Share → MeTube" from YouTube, YouTube Music, a browser, anywhere
  that shares `text/plain`. The link is pulled out of the share text, options are shown,
  one tap sends it.
- **Music first** — defaults to audio/FLAC with cover art (configurable). Video is one
  chip away.
- **Downloads tab** — live queue with percent, speed and ETA (polling `/history`,
  1.5 s while something is running), finished library with size and age, tap-through to
  copy the source link or download the file, delete with confirmation.
- **Add tab** — paste or type a URL, same options form.
- **Web UI tab** — the real MeTube UI in a WebView for subscriptions, cookies, folder
  browsing and yt-dlp overrides. Back button navigates inside the page.
- **Settings** — server URL, optional HTTP basic auth, default type/format/quality,
  default subfolder, name prefix, "skip the share sheet" for one-tap downloads.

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

## Notes

- `minSdk 26`, `targetSdk 35`, Compose Material3, dark only.
- Cleartext HTTP is allowed so a plain `http://192.168.x.x:8081` server works.
- Basic auth only kicks in when a username is set.
- The app is LAN/VPN-only by default (`https://metube.tngg.cc` goes through nginx-proxy-manager).
