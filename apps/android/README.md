# p0s for Android

Print Google Keep notes (or any shared text and pictures) on the p0s receipt printer.

In Keep, open a note → ⋮ → **Send** → **Print receipt**. The app shows the server's preview of the receipt,
lets you edit it, prints it, and waits up to 20 s to say whether it printed or what the printer is waiting on
(e.g. out of paper). Pictures attached to the note print as their own receipts.

Files can be shared too, each printed as its own receipt (the preview shows each one and how much paper it takes):

| File | How it prints |
| --- | --- |
| Images, including SVG | `POST /print/image`; the server draws SVGs at the paper's width |
| PDF | each page rendered on the phone (`PdfRenderer`, up to 20 pages), then `POST /print/image` |
| XML, other text files | `POST /print/text`, so server modules convert what they recognise (BeerXML → recipe card) |

## How a note is printed

`NoteDocument` turns the note into ReceiptLine and sends it to `POST /print`:

- the title, wide, tall and bold, then a rule;
- the body left-aligned and printed literally (ReceiptLine markup is escaped, like the API's `/print/text`);
- Keep's checkboxes (☐ / ☑) as `[ ]` / `[x]`, since the printer's code page has no glyphs for them;
- emoji dropped.

## Server

The launcher screen sets the API address. The default is `http://berry.local:8080/api` (nginx's plain-HTTP port).
If the phone can't resolve `berry.local`, use the Pi's IP address. To use HTTPS instead (`https://berry.local/api`),
install Caddy's root certificate on the phone (Settings → Security → Encryption & credentials → Install a
certificate → CA certificate). The app trusts user-installed CAs for that reason.

## Build

Kotlin, Jetpack Compose, OkHttp and kotlinx.serialization. It needs JDK 17 and the Android SDK (platform 35):
`brew install openjdk@17`, then `sdkmanager "platforms;android-35" "build-tools;35.0.0"`.

```bash
cd apps/android
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties   # once
./gradlew test              # unit tests: note parsing, ReceiptLine escaping, the HTTP client (MockWebServer)
./gradlew installDebug      # build and install on a phone connected over adb
./gradlew assembleRelease   # minified APK, signed with the debug key
```

Or open `apps/android` in Android Studio. CI builds a debug APK on every push and attaches it to the run as the
`p0s-android` artifact.
