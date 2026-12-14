# Google's developer verification and installing this app outside Google Play

This app is not on Google Play, so it is installed from the APK on the
[Releases page](https://github.com/Vader-Femi/Gallery/releases) or from Android Studio. Google is changing what Android
allows for apps installed that way. This page says what is happening, what to do as the maintainer, and what a person
installing the APK will see. **Written in December 2026 from Google's own pages (listed at the end); the rules were still
being rolled out, so check the links before acting on a date.**

## What is happening

- Google now asks developers whose apps are installed on *certified* Android phones to **register** them: the
  package name together with the fingerprint of the key that signs the app, tied to a developer account.
  It confirms *who* made the app; it does not look at what the app does.
- **30 September 2026:** it took effect in Brazil, Indonesia, Singapore and Thailand, at first for installs from
  Google Play and a list of phone makers' app stores. An app that is not registered can no longer be newly installed
  there.
- **2027:** Google says it will extend to apps from any source on certified devices, everywhere. That is when a person
  who downloads the APK from GitHub is affected. No exact date was given.
- **Sideloading is not banned.** Google describes three ways that stay open:
  1. the app's developer is registered (then the APK installs as always);
  2. the *advanced flow*: a person can install an app from an unregistered developer after a one-time setup and
     acknowledging the risk (see Google's FAQ, below);
  3. `adb install`, which Google says stays exempt, and Android Studio's Run button, which uses it.

## What this means for this app

| Who | Before registration | After registration |
| --- | --- | --- |
| You, on your Pixel, running from Android Studio or `adb install` | Nothing changes | Nothing changes |
| You or others installing the Releases APK in a country where it applies | Blocked or the advanced flow | Installs as today |

Registration is tied to two things in this repository, and both must stay as they are:

- the **package name** `com.femi.gallery` (`applicationId` in `app/build.gradle.kts`);
- the **release signing key**, the one in the workflow's secrets (`RELEASE_KEYSTORE_BASE64`, see `release.yml`).
  Builds made on your own computer without those secrets are signed with a throw-away debug key. That key is not the
  one to register, and an app signed with it is only for testing through Android Studio or `adb`.

If the release key is ever replaced, the new key must be registered too, and an installed copy cannot be updated by an
APK signed with another key anyway.

## Which account to choose

| | Limited distribution | Full distribution |
| --- | --- | --- |
| Fee | Free | One-time US$25 |
| Government ID | No | Yes |
| Who can install | Up to **50** devices that the owner of each device has authorised (some Google pages still say 20; check the page when you sign up) | Anyone |
| Sign-up needs | A Google Account with 2-step verification, and a Google payments profile (for your legal name and address) | The same, plus identity verification |
| Fits | Family, friends, your own phones | Public downloads from the Releases page |

The repository is public and the README invites anyone to use the app, so the question is **who is meant to install the
APK**. For your own phones and a few people, the free limited account is enough. If anyone should be able to download
from GitHub after 2027 and install without the advanced flow, you need the full account, which also needs a way to pay
the fee from where you are (Google says it is working on more payment methods). A limited account can be converted to a
full one later.

## What to do, as the maintainer

These steps are yours; they need your Google Account.

1. **Create the account.** Open the [Android Developer Console](https://developer.android.com/developer-verification/guides/android-developer-console)
   and sign up with your Google Account (2-step verification on, payments profile linked). Choose limited or full as
   above. For full, complete the identity check.
2. **Get the fingerprint of the release key.** From the keystore file that you stored in the secret (the alias is the
   secret `RELEASE_KEY_ALIAS`):

   ```bash
   keytool -list -v -keystore release.jks -alias <your alias>
   ```

   Copy the line `SHA256:` of the certificate fingerprints. To check an APK you already published instead (it must be the
   one signed with the release key), the Android SDK build tools have:

   ```bash
   apksigner verify --print-certs gallery-v1.2.N.apk
   ```

   and look for `certificate SHA-256 digest`. The two must match. Never put the keystore or its passwords anywhere
   public.
3. **Register the package.** In the console, on the Packages page: enter `com.femi.gallery`, add the SHA-256 fingerprint
   (the status becomes *In review*), and **prove that you own it**: the console gives a snippet that has to be in the
   `assets` folder of an APK signed with that key, which you then upload.
   - Put the file as the console says in `app/src/main/assets/` (it is only a challenge, nothing secret).
   - Build with the release workflow (push to `production` or run it by hand): the APK it publishes is signed with the
     release key. Upload that APK in the console.
   - The file may stay in the repository or be removed after the status is *Registered*.
4. **Wait for the email**; the status in the console becomes *Registered*. For a limited account, also authorise your
   devices: Google's flow uses a QR code or link that the owner of each device opens and accepts, then it appears in the
   console. Allow some days; Google says registering and authorising can take time.
5. **Check it:** on your Pixel, download the APK from the Releases page and install it as a stranger would. Then tick
   item 6b of the to-do list in the README.

## What a person installing the APK should be told

The README says it. In short: download the APK from the Releases page, allow your browser or file manager to install
apps, install. If Android refuses because the developer is not verified, the options are Google's advanced flow (one-time
setup in Android's settings) or installing with `adb install`. Updating works only from an APK signed with the same key.

## Sources (Google, read on 13 December 2026)

- [Understanding Android developer verification](https://support.google.com/android-developer-console/answer/16561738) (Android Developer Console Help)
- [Register on Android Developer Console](https://developer.android.com/developer-verification/guides/android-developer-console)
- [Register for limited distribution on Android devices](https://developer.android.com/developer-verification/guides/limited-distribution)
- [Android developer verification: FAQ and the advanced flow](https://developer.android.com/developer-verification/guides/faq#advanced-flow)
- [Android Developers Blog: balancing openness and choice with safety](https://android-developers.googleblog.com/2026/03/android-developer-verification.html)
