# Suna

An Android app that says payment amounts aloud. When eSewa, Khalti, IME Pay or a bank app shows a
payment notification, Suna reads the amount and speaks it in Nepali or English.

Suna never moves money, never asks for a wallet PIN, and has no internet permission.

## Try it on a phone

`Suna-test.apk` is a test build for Android 8 or newer.

1. Copy it to the phone and open it. Allow installing from that app if asked.
2. On Android 13 or newer the notification switch may be grey for an app installed this way. Open
   Settings > Apps > Suna, tap the three dots, choose "Allow restricted settings", then try again.
3. Follow the four setup screens, then send Re 1 from another phone.

If Play Protect blocks the install, run the project from Android Studio over USB instead.

## Open in Android Studio

Open this folder, let it sync (needs internet and the Android 16 SDK), then press Run. Uninstall the test APK
first, because Android Studio signs with a different key.

- Tests: `./gradlew test`
- Play Store file: Build > Generate Signed App Bundle. Keep that key safe and out of this folder.

## Where things are

| Path | What it does |
|---|---|
| `core/PaymentParser.kt` | Reads amount, direction, name and transaction ID from text |
| `core/DuplicateGuard.kt` | Stops one payment being spoken twice |
| `core/Phrase.kt` | Picks the voice clips for an amount |
| `core/Wallets.kt` | Known wallet apps, and chat apps that are never trusted |
| `listener/PaymentListener.kt` | Receives notifications from Android |
| `voice/` | Plays clips, handles queue, calls and volume |
| `data/` | Settings and history, stored on the phone |
| `data/Exporter.kt` | Writes history as a PDF or CSV file |
| `data/Cleaner.kt` | Finds payments older than 60 days, and moves them to deleted history when the user confirms |
| `Engine.kt` | Connects all of the above |
| `ui/` and `assets/ui/` | The screens. `strings.js` holds all Nepali and English text |
| `tools/make_voice.py` | Makes the voice files, four voices per language. `--list` prints every clip to record with a real person |
| `tools/logo.py` | Draws the logo and app icons |
| `logo/` | Logo files, with the 512 px icon for the Play Store |
| `tools/make_preview.py` | Makes a browser preview of the app |

Kotlin files are in `app/src/main/java/com/suna/speaker/`.

## When a wallet message is not understood

The app stays silent and saves it under Settings > Help > Messages not understood. Copy it, remove names and
numbers, add it as a test in `CoreTest.kt`, then adjust the patterns in `PaymentParser.kt`.

## Before the Play Store

- Collect real messages from each wallet and add them to the tests.
- Have a Nepali speaker listen to all the numbers from 0 to 99.
- Test on Xiaomi, Oppo, Vivo and Samsung with the screen off for several hours.
- Check that the name "Suna" and the ID `com.suna.speaker` are free. The ID can't change after upload.
- Publish a privacy policy and complete Play Console's data safety and financial features forms.

## Credits

The voice licences ask for credit. It is not shown in the app, so keep these lines in the Play Store description.
A copy ships inside the app as `assets/CREDITS.txt`.

- Nepali voice: made with Piper from OpenSLR 43 by Google, CC BY-SA 4.0
- English voice: made with Piper from LibriTTS, CC BY 4.0
- Fonts: Anek Devanagari by Ek Type, and Poppins (letters in the logo), SIL Open Font License
