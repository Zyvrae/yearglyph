# yearglyph

A private notebook for one year: text, an optional mood and up to 3 photos a day. Each day gets a dot symbol, its glyph.

## Rules
- Kotlin, one module, Gradle KTS, Compose, Room 3. minSdk 26. Package `io.github.zyvrae.yearglyph`. Look versions up, never from memory.
- Mood in words: left to right bad to good, down to up tired to energetic. "Bad day", "Okay day", "Good day".
- No internet permission, no analytics, no libraries beyond AndroidX without a strong reason.
- Never lose text. Never use a destructive Room migration: every schema change needs a migration and a test. Schemas are in `app/schemas`.
- Exports store photos uncompressed and read themselves back. Never call `setLevel` on a zip: Android 11 corrupts it, and the JVM tests cannot see that.
- Every change to a day goes through `Journal`. Text on screen belongs to `DayEditor`, and editors come only from `App.editors`: one with unsaved words is handed out again, never doubled. Anything open on top of a day carries the date it was opened for; never read `editor.date` at the moment of a tap. The day does not change until it is closed.
- `Journal` never holds its lock on the main thread: leaving the app blocks that thread for a last save.
- Work in `App.scope` catches its errors and says in words what happened. Only the message of a `Refused` is ever shown.
- Must be smooth on an OPPO A53. Anything that moves is read while placing or drawing, not while composing. Fading layers use `ModulateAlpha`. No live blur. Gradients only for the radial glows and the black fade behind the bottom bar.
- Look: black `#000000`, text `#F4F4F2`, quiet `#9A9CA3`, panels `#17181B`, raised `#2B2D33`. Colour means mood and nothing else.
- Doto Black (capitals, 36 sp or more) only for the big date, the month, the year and the mood question. Onest everywhere else, sentence case.
- Touch targets 48 dp, TalkBack labels, works at 200% text and in landscape, follows "remove animations". No streaks: a blank day is never shown as bad.
- Not yet: recap, video, notifications, app lock.
- Not wanted: accounts, cloud, AI, habits.

## The glyph rule (never change it)
- 5 x 5 dots mirrored left to right = 15 cells, index `row * 3 + column`, column 2 is the axis.
- SplitMix64 seeded with `year * 1000 + dayOfYear` drives a Fisher-Yates shuffle of the cells. Never `hashCode` or a platform random.
- Lit cells = 4 for any entry, + 1 at each of 1, 10, 25, 50, 100, 200 words, + 1 per photo, lit in shuffled order.
- Colour from mood x: `#FF3B30`, `#F4F4F2`, `#7AA8FF`, mixed in sRGB. No mood = middle.
- `GlyphTest` pins exact results. If it fails, the code is wrong, not the test.

## Signing
One key for ever. SHA-256 of its certificate:
`7F:BE:37:31:63:DE:88:66:FA:F8:C2:26:2B:ED:8F:1D:3B:3E:70:AF:64:2E:DB:B0:F5:09:8F:CA:8C:22:73:2B`
Never make a new one and never commit it. Locally it comes from the git-ignored `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`), in Actions from secrets. Raise `versionCode` with every release.

## Releases
1. Claude opens a PR and sends the signed APK, with `versionCode` and `versionName` raised.
2. The owner tests it on the phone and merges. Claude never merges.
3. Claude then publishes a pre-release `vX.Y.Z` from `main` with the APK attached. Same signing key, never in the repo.
4. If GitHub refuses the release, Claude gives a prefilled link instead: `https://github.com/Zyvrae/yearglyph/releases/new?tag=vX.Y.Z&target=main&prerelease=true&title=...&body=...`

## Commands
- `./gradlew testDebugUnitTest` runs the tests
- `./gradlew recordRoborazziDebug` writes `app/screenshots`. Look at them after every change to the UI.
- `BreakTest` holds one test for every way the app was once broken. A new bug gets its failing test there first.
- `./gradlew assembleRelease` builds the signed APK
