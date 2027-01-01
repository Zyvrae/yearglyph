# yearglyph

A private notebook for one year: text, an optional mood and up to 3 photos a day. Each day gets a dot symbol, its glyph.

## Rules
- Kotlin, one module, Gradle KTS, Compose, Room 3. minSdk 26. Package `io.github.zyvrae.yearglyph`. Look versions up, never from memory.
- No internet permission, no analytics, no libraries beyond AndroidX without a strong reason.
- Never lose text. Never use a destructive Room migration: every schema change needs a migration and a test. Schemas are in `app/schemas`.
- Exports store photos uncompressed and read themselves back. Never call `setLevel` on a zip: Android 11 corrupts it, and the JVM tests cannot see that.
- Every change to a day goes through `Journal`. Text on screen belongs to `DayEditor`.
- Must be smooth on an OPPO A53. No live blur. Glows are radial gradients.
- Look: black `#000000`, text `#F4F4F2`, quiet `#9A9CA3`, panels `#17181B`. Colour means mood and nothing else.
- Doto Black (capitals, 36 sp or more) only for the big date, the year and the mood question. Onest everywhere else, sentence case.
- Touch targets 48 dp, TalkBack labels, works at 200% text, follows "remove animations". No streaks: a blank day is never shown as bad.
- Not wanted: recap, video, accounts, cloud, AI, habits, notifications, app lock.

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

## Commands
- `./gradlew testDebugUnitTest` runs the tests
- `./gradlew recordRoborazziDebug` writes `app/screenshots`. Look at them after every change to the UI.
- `./gradlew assembleRelease` builds the signed APK
