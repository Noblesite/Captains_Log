# captains-log

Captain’s Log is a private sideload-only Android project with a phone app and a Wear OS companion app. The watch captures a transient speech note, sends it to the phone over the Wearable Data Layer, and the phone timestamps and stores the note in a Room database.

There is no cloud backend and no Play Store publishing assumption.

Application id used by both device APKs for Wear Data Layer routing: `net.noblesite.captainslog`

Wear source namespace: `net.noblesite.captainslog.wear`

## Branding

Captain’s Log uses a Starfleet-inspired, original visual language: dark space-gray surfaces, federation-gold accents, light text, and subtle blue system highlights. The launcher mark is an original abstract delta/chevron with a log node and document lines; it does not copy protected Star Trek logos or exact LCARS interface assets.

The app is designed as a private personal event log for factual legal/event documentation. Decorative stardates may appear in the UI, but legal-use timestamps are always standard local and UTC timestamps stored in the database and used in exports.

## Modules

- `mobile`: phone app, Compose UI, Room database, export, and Wearable Data Layer listener.
- `wear`: Wear OS app, native speech recognition intent, command phrase cleanup, and Data Layer send.

## MVP Workflow

1. Launch Captain’s Log on the watch.
2. The watch requests microphone permission if needed, then starts a local `SpeechRecognizer` session.
3. Speak a note. Brief pauses commit the current speech segment and listening resumes.
4. Saying `computer end log`, `captain end log`, `end captain’s log`, or `end log` automatically finalizes the note. The matcher also tolerates common watch transcription mistakes such as `and captin’s log`. The raw recognition result is preserved as much as possible, and the cleaned entry removes the command phrase.
5. Tap `Send Now` to send the best current transcript without an end phrase.
6. The watch sends the note to the phone on `/captains-log/note`.
7. The phone receives the message, timestamps it locally at receipt time, and inserts a row in `log_entries`.
8. The phone UI displays one chronological document grouped by local date.
9. Export regenerates the text document from the Room database each time.

## Build

From the project root:

```bash
./gradlew --no-daemon assembleDebug
```

Debug APK outputs:

- Phone: `mobile/build/outputs/apk/debug/mobile-debug.apk`
- Watch: `wear/build/outputs/apk/debug/wear-debug.apk`

## Running the Application

Phone:

Run `mobileDebug` or the `:mobile` app configuration on an Android phone, such as the Samsung S24 Ultra.

Watch:

Run `wearDebug` or the `:wear` app configuration on a Wear OS device, such as the Pixel Watch 2.

Do not deploy the Wear APK to a phone. Android will reject installation because Wear OS shared libraries such as `com.google.android.wearable` are unavailable on handheld devices. Android Studio may also warn `missing feature: WATCH` if the selected deployment target is a phone while the active run configuration is the Wear module.

The phone and Wear APKs intentionally share the same `applicationId` because Wear Data Layer routing expects both sides of the companion app to identify as the same app. Device targeting is enforced by the separate run configurations and by the Wear manifest requiring `android.hardware.type.watch`.

## Debugging Data Layer Delivery

Both apps emit privacy-conscious Logcat entries that include payload sizes, node names, message paths, and database insert ids without printing full note text.

Useful filters:

```bash
adb logcat -s CaptainsLogPhone
adb -s <watch-serial> logcat -s CaptainsLogWear
```

Expected successful flow:

1. Watch log shows speech transcript length.
2. Watch log shows connected node count and a `Message send succeeded` line.
3. Phone log shows `Message received path=/captains-log/note`.
4. Phone log shows `Inserted watch log entry id=...`.

## Security and Reliability

The phone app prompts for biometric authentication, with device credential fallback on supported Android versions, before showing the native log UI. This is intended to prevent accidental access or deletion by someone handling the phone.

Deletes are soft deletes and require a confirmation dialog. The active log and export hide soft-deleted rows, but the app does not hard-delete database records.

Watch-originated notes have short-window duplicate protection. If the same watch payload is received again within two minutes, the phone keeps the existing database row and logs `Skipped duplicate watch log entry` in Logcat.

The phone header shows a lightweight status strip with the active entry count and the most recent watch sync timestamp.

## Sideload

Enable developer options and USB debugging on the phone and watch.

Install phone APK:

```bash
adb install -r mobile/build/outputs/apk/debug/mobile-debug.apk
```

Install watch APK through a paired/debug-connected watch:

```bash
adb -s <watch-serial> install -r wear/build/outputs/apk/debug/wear-debug.apk
```

For Wi-Fi debugging on Wear OS, connect the watch with Android Studio Device Manager or `adb connect <watch-ip>:<port>`, then use that watch serial in the install command.

## Pairing Notes

- The phone and watch must be paired through Wear OS and signed with compatible debug builds.
- The phone app must be installed for watch notes to become durable log entries.
- The watch app stores no database state. Failed sends remain only as transient retry state while the watch activity is open.
- Data Layer delivery depends on the paired devices being reachable.

## Export

Tap `Export Log` in the phone app. On Android 10 and newer, Captain’s Log writes:

```text
Documents/CaptainsLog/CaptainsLog.txt
```

The export is regenerated from active Room rows every time. It is not a separate source of truth.

## Data Model

The phone database table is `log_entries` with:

- `id`
- `createdAtUtc`
- `createdAtLocal`
- `source`
- `rawText`
- `cleanedText`
- `updatedAtUtc`
- `isDeleted`

Deletes are soft deletes. Edits update `cleanedText` and preserve the original `rawText`.

## Known Limitations

- No conflict recovery for a watch send after the activity closes.
- Export fallback on Android 8-9 writes to app-specific external Documents storage.
- Speech recognition quality depends on the Wear OS system recognizer available on the watch.

## Future TODOs

- Add undo for soft delete.
- Add richer export formats such as PDF or DOCX.
- Add optional phone-side voice/manual capture.
- Add instrumentation tests for Data Layer receive and export flows.
