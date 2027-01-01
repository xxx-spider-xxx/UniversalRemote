# UniversalRemote

An Android TV remote-control app. Discovers TVs on the local network, keeps saved TVs with a
stored certificate pin, and drives them over each vendor's protocol.

## Supported control paths

| Target | Transport | Notes |
| --- | --- | --- |
| Samsung Tizen | WebSocket + `/api/v2/channels/samsung.remote.control` | Key events, text via `textInput` |
| LG webOS | HTTP `sdcp` / `bipty` commands | Text via `textinput/inputText` |
| Roku | ECP over HTTP (`/keys/...`, `/input/literal`, `/query/keyboard`) | Per-character text input |
| Android TV / Google Cast | Protobuf over TCP 5555 (DIAL/CCA style) | Per-character key injection |
| Generic IR blaster | Raw IR patterns | Fallback for anything else |
| Wake-on-LAN | UDP broadcast magic packet | Best-effort; the UI states this honestly |

## Certificate pin re-trust

Saved TVs store a pin derived from the TV's TLS certificate. If the certificate changes ( renewed
cert, different device on the same IP, MITM), the connection is refused and the app surfaces a
re-trust prompt built from the shared pure functions in
`app/src/main/java/com/example/universalremote/tv/CertMismatchHandling.kt`. Re-trusting replaces the
stored pin; the unencrypted fallback is only allowed when no pin can be established.

## Building

Requires JDK 17+ (developed on JDK 25) and the Android SDK. `local.properties` holds the local SDK
path and is git-ignored.

```
gradlew :app:assembleDebug          # build the debug APK
gradlew :app:testDebugUnitTest      # 47 unit tests across 12 suites
gradlew :app:ktlintSourceCheck      # lint app/src with the ktlint CLI
gradlew :app:ktlintSourceFormat     # auto-format app/src
gradlew :app:ktlintCheck            # lint the .kts build scripts (ktlint-gradle plugin)
```

`check` depends on `ktlintSourceCheck`, so `gradlew check` runs lint plus tests.

### Why the custom lint tasks exist

ktlint-gradle 13.1 running against AGP 9 registers only `ktlintKotlinScriptCheck` — it does not
create per-source-set tasks, so `app/src` would silently go unlinted. The `ktlintSourceCheck` /
`ktlintSourceFormat` tasks in `app/build.gradle.kts` invoke the ktlint 1.5.0 CLI directly over
`src/main`, `src/test` and `src/androidTest`. Style is configured in `.editorconfig`
(android_studio style, 4-space indent, 120 columns, and PascalCase allowed for `@Composable`).

## Release signing

Release builds are signed with `keystore/universalremote.jks` using the credentials in
`keystore.properties`. Both are git-ignored, so a fresh checkout has no signing material and falls
back to the debug key — the build still succeeds, it is just not release-signed.

To set this up on a new machine:

```
copy keystore.properties.example keystore.properties
# then edit keystore.properties with your real keystore path and passwords
```

To verify an APK is signed with the release key:

```
%ANDROID_SDK%\build-tools\<version>\apksigner.bat verify --print-certs app\build\outputs\apk\release\app-release.apk
```

Expected signer DN: `CN=UniversalRemote, O=spider, C=US`.

## Testing status

- Unit tests: passing (Samsung 8, LanTlsClient 6, AndroidTvProtocol 5, CertMismatchHandling 4,
  LG 4, Roku 4, IrBlaster 4, TvNetworkUtils 4, WakeOnLan 3, TvDiscovery 2, ProtoCodec 2, 1 example).
- On-device behaviour — the re-trust banner and the per-brand text injection — is **not yet
  verified**; no TV/emulator was attached during development.

## CI

`.github/workflows/ci.yml` runs ktlint (sources and scripts), the unit tests, and the debug build
on every push to `main`, and uploads the test reports plus the APK as artifacts.