# Firebase Google sign-in

The production Firebase project is **`quanta-share-100coldice`** (project number `950585231052`). Google sign-in, the production web domain and the release/local-development signing fingerprints are configured. The combined Android configuration is stored locally in the ignored `app/google-services.json` and in the GitHub Actions secret `QS_FIREBASE_ANDROID_JSON`.

Release app: `1:950585231052:android:bc250e54453d0887d9a469`. Debug app: `1:950585231052:android:5423e66792c2d536d9a469`. Local debug Google login uses the registered development certificate. GitHub debug builds use the runner's temporary certificate, so use the signed release APK for Google login. Firebase's client IDs are not admin credentials.

Quanta uses Firebase Authentication to verify Google accounts. The existing Quanta database stores each account's cloud library, folders and upload metadata under its verified Firebase UID. Files continue using Quanta's encrypted storage; Firebase Storage and Firestore are not required for this integration.

## Firebase console setup

1. Create one Firebase project for the Android app and website. In **Authentication → Sign-in method**, enable **Google**, choose a support email, and save. Do not enable anonymous Firebase sign-in for Cloud access.
2. In **Project settings → Your apps**, register the release Android package **`app.quantashare.android`**. Register **`app.quantashare.android.debug`** as a second Android app for CI and development.
3. Add the **SHA-1 and SHA-256** fingerprints of the existing release signing certificate to the release app. Add debug signing fingerprints to the debug app. `./gradlew signingReport` prints certificate fingerprints; preserve the existing release key so installed apps can update. If distributing through Google Play, also add the Play App Signing certificate fingerprints.
4. Download the updated **`google-services.json` after enabling Google**. It must include the Web OAuth client ID, which the app reads from the generated `default_web_client_id` resource. The OAuth client must belong to this same Firebase project.
5. Use a combined `app/google-services.json` whose `client` entries include **both packages**. Alternatively, put the corresponding config files at `app/src/release/google-services.json` and `app/src/debug/google-services.json`. A build with Firebase configured must have matching configuration for each variant that CI builds.
6. Add the combined JSON text as the Android repository's GitHub Actions secret **`QS_FIREBASE_ANDROID_JSON`**. Trusted CI runs write it into the build; pull requests and unconfigured development CI still compile and display a clear sign-in setup message. Production `main` builds require this secret, validate both packages and the release signing certificate, and inspect the optimized release APK for the Google OAuth and Firebase resources. This is Firebase's client configuration, not a service-account private key.
7. Register a Web app in the same Firebase project and supply its Firebase config to the web repository. In **Authentication → Settings → Authorized domains**, add the exact production host **`quanta-share.100coldice.workers.dev`**, and any domain you actually deploy. Add localhost only for local development. Configure the Google OAuth consent branding and publish its audience when ready for public users.
8. Configure `FIREBASE_PROJECT_ID` in the independent [Quanta Share API](https://github.com/Pyrexus/Quanta-Share-API), apply its account/session database migration, and deploy the backend before enabling the configured Android release. Configure the web Firebase client separately in [Quanta Share web](https://github.com/Pyrexus/Quanta-Share). The Android API and website origins are described in [API integration](API.md).

The useful configuration to send is the Android `google-services.json`, the Web `firebaseConfig` object, and the Firebase project ID. Do not send a service-account JSON, signing key, private key, or admin credential.

## Account behavior and protection

- Signed-out users can use ordinary sharing. Saving to Cloud opens Settings and requires Google sign-in first.
- Google supplies the profile name and image. A successful sign-in immediately refreshes the library. Firebase restores the device's login, and logging back in on another device resolves the same account.
- On first sign-in, the app submits its existing recovery capability to preserve the old library. Successful verified migration clears that old key from the encrypted local vault. Existing-account migration also rebinds pending local uploads to the confirmed account owner.
- Quanta cloud sessions expire with the Firebase ID token and refresh through Firebase before expiry. Background publication can refresh its session after long transfers. Upload records retain their account owner so switching accounts does not publish one person's files into another account.
- Logout revokes the current Quanta session when online, signs out of Firebase, clears Credential Manager session state, and removes the local account and cloud listing. Offline server sessions retain their existing expiry.
- The app disables backups, restricts network traffic to HTTPS, and stores cloud capabilities and transfer history in its Android Keystore protected AES-256-GCM vault. Firebase manages its own credentials in the app's protected storage.
- Keep Firestore and Firebase Storage closed if you create them independently; this app has no direct access to them. Protect the production database credentials and Quanta encryption keys on the server, preserve backups, and monitor errors. Encryption does not replace backup or restore validation.

Verify the configured release with a real Google account: sign in, save a file, sign out, sign in again, and verify the library from Android and the web. Test a second account to confirm isolation. Unconfigured automated builds cannot perform real Google authentication.

Official setup: [Firebase Google authentication for Android](https://firebase.google.com/docs/auth/android/google-signin), [Credential Manager Google sign-in](https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation), [Firebase client configuration](https://firebase.google.com/docs/projects/learn-more#config-files-objects).
