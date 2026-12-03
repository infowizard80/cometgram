## Cometgram for Android

Cometgram is an **unofficial** messaging app that uses the [Telegram API](https://core.telegram.org/api).
It is not made by Telegram and is not affiliated with or endorsed by Telegram. Telegram is a trademark of its owner.

Google Play: [com.russiatelegram](https://play.google.com/store/apps/details?id=com.russiatelegram) ·
Privacy policy: https://infowizard80.github.io/cometgram/privacy/

This repository contains the complete source code of Cometgram, published under the
[GNU General Public License v2.0](LICENSE). It is based on the official open-source
[Telegram for Android](https://github.com/DrKLO/Telegram) app, version 13.3.1 (upstream commit
`5fc363d`). All Cometgram changes are in the commit(s) on top of that upstream commit.

### Main changes compared with upstream
- New name, icon, colours and texts (Cometgram); package name `com.russiatelegram`.
- Google Play policy compliance: no `REQUEST_INSTALL_PACKAGES`, no in-app APK opening or installing,
  no self-update, no `READ_CALL_LOG`, non-Play build flavours disabled.
- In-app purchases (Telegram Premium/Stars), TON wallet features and TON dice disabled
  (`BuildVars.STORE_POLICY_SAFE_MODE`).
- Sign in with a QR code (`CometgramQrLogin`), clear explanation before the contacts permission.
- Turkish translation of the Cometgram texts.

### Building your own app from this code
Please follow Telegram's rules for API developers (https://core.telegram.org/api/terms):
1. **Obtain your own `api_id`** at https://my.telegram.org. Do not use Cometgram's or Telegram's.
2. Do not call your app "Telegram" (unless it is clearly marked as unofficial) and do not use the
   Telegram logo or the Cometgram logo.
3. Publish your own source code too, as the licence requires.

Build steps (Android Studio, NDK 27.2.12479018, SDK 36):
1. Clone the upstream submodules: `git submodule update --init --recursive --depth=1`.
2. Create `local.properties` in the project root with:
   ```
   TG_APP_ID=<your api_id>
   TG_APP_HASH=<your api_hash>
   COMETGRAM_STORE_FILE=<path to your keystore>
   COMETGRAM_STORE_PASSWORD=...
   COMETGRAM_KEY_ALIAS=...
   COMETGRAM_KEY_PASSWORD=...
   ```
   The build stops if `TG_APP_ID` / `TG_APP_HASH` are missing; there is no fallback to another api_id.
3. Create your own Firebase project and put your `google-services.json` into `TMessagesProj_App/`
   (the file in this repository is the upstream sample and will not work for your package name).
4. Change the package name (`APP_PACKAGE` in `gradle.properties`) to your own.
5. Build the `afatDebug` variant for testing, or `bundleAfatRelease` for an app bundle.

### Contact
oyunhastasi421@gmail.com
