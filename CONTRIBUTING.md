# Contributing to ContextBridge

Thanks for helping! The fastest way to make ContextBridge better for everyone is to **make it work with more AI apps**.

## Add support for a new AI app

Most chat apps already work with the default reader. If one doesn't (missing messages, wrong User/AI labels, buttons leaking into the transcript):

1. **Install a debug build** and enable the service (see the README's *adb developer workflow*).
2. **Dump the screen** with the chat open:
   ```sh
   adb shell uiautomator dump /sdcard/d.xml && adb pull /sdcard/d.xml
   ```
   Look for the chat list (`scrollable="true"`), how a message row is nested, and the x-position of user vs AI text.
3. **Capture with logs:**
   ```sh
   adb logcat -s CtxBridge &
   adb shell am broadcast -a com.contextbridge.debug.CAPTURE
   ```
   Debug builds log every row (`row=… text=… paras=…`) and every page edge that failed to overlap.
4. **Add a profile** in [`AppProfile.kt`](app/src/main/java/com/contextbridge/capture/AppProfile.kt), usually a few lines:
   ```kotlin
   "com.example.aichat" to AppProfile(
       skipClickable = false,                         // if message bubbles are clickable (not long-clickable)
       chromeText = listOf(Regex("^Thought for .+")), // status lines that are not conversation
   ),
   ```
   If User/AI detection is wrong, extend `DefaultRoleStrategy` (view-ID hints) or add a new `RoleStrategy`.
5. **Record what you found** in [`docs/FINDINGS.md`](docs/FINDINGS.md) using the template there, and add the app to the README's *Supported apps* table.
6. Open a pull request with the app version and Android version you tested on.

## Other contributions

- **Bugs:** open an issue with your device, Android version, the chat app and its version, and (if you can) the `adb logcat -s CtxBridge` output.
- **Features:** open an issue first so we can agree on scope. ContextBridge stays small, private and serverless: no analytics, no backend, no accounts.
- **Translations and UI polish** are welcome.

## Code style

- Kotlin, Jetpack Compose, Material 3. Keep files focused and comment the *why*.
- Don't log message text in release builds (see `BuildConfig.DEBUG` checks).
- Run `./gradlew assembleDebug` before opening a PR. CI builds every push.

By contributing you agree your code is released under the [MIT License](LICENSE).
