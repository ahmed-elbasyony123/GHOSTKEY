# GhostKey Repository Maintenance Checklist

Whenever making commits or pull requests that add features, change files, or prepare releases, **keep documentation and F-Droid metadata synchronized in the same commit**:

1. **`README.md`**:
   - Update feature highlights, Repository Structure tree, Wire Protocol v2 message types, CI/CD details, and test counts (`server/test/` count and `android/app/src/test/` suite count) whenever code changes affect them.

2. **`fastlane/metadata/android/{en-US,ar}/`**:
   - Keep `full_description.txt` and `short_description.txt` accurate (note: `title.txt` ≤ 30 chars, `short_description.txt` ≤ 80 chars).
   - Keep changelogs (`changelogs/<versionCode>.txt`) strictly **≤ 500 characters** in both `en-US` and `ar`.

3. **F-Droid & Versioning Consistency**:
   - Keep `android/app/build.gradle.kts` (`ciVersionCode` / `ciVersionName` fallbacks) and `metadata/com.ghostkey.app.yml` (`Builds`, `CurrentVersion`, `CurrentVersionCode`, `commit`) aligned before tagging an F-Droid release.
   - Never commit `android/app/src/main/jniLibs/` binaries or `*.jks` keystore files.

4. **Verification**:
   - Run `cd server && npm run check && npm test` whenever `server/` or shared protocol logic is modified.
   - Avoid running Gradle locally unless explicitly requested (Android builds run on GitHub Actions CI).
