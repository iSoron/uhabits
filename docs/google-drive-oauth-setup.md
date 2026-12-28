# Google Drive OAuth Setup (`play` flavor)

The `play` flavor supports opt-in daily CSV archive backups (`habits-YYYY-MM-DD.zip` and `latest.zip`) to the user's own Google Drive (`LoopHabitTracker/exports/`). No secrets or client secrets are stored in this repository.

Authorization uses Google Play Services `Identity.getAuthorizationClient()` with the least-privilege `https://www.googleapis.com/auth/drive.file` scope, which only grants access to files and folders created by this app.

## 1. Create / Select a Google Cloud Project

1. Open [Google Cloud Console](https://console.cloud.google.com/).
2. Create a new project or select an existing one.
3. Go to **APIs & Services → Library**, search for **Google Drive API**, and click **Enable**.

## 2. Configure the OAuth Consent Screen

1. Go to **APIs & Services → OAuth consent screen**.
2. Choose **External** (or **Internal** for Google Workspace-only testing).
3. Fill in the app name, support email, and developer contact email.
4. Under **Scopes**, add:
   - `https://www.googleapis.com/auth/drive.file`
5. If the app is in **Testing** publishing status, add your test Google account(s) under **Test users**.

## 3. Register Android OAuth Client ID(s)

`AuthorizationClient` identifies your Android app by its **package name** and **signing certificate SHA-1**—no client secret is shipped in the APK.

1. Go to **APIs & Services → Credentials → Create Credentials → OAuth client ID**.
2. Select **Application type: Android**.
3. Set **Package name** to:
   ```text
   org.isoron.uhabits
   ```
4. Obtain your signing certificate **SHA-1** fingerprint:
   - **Debug keystore** (default Android Studio / Gradle debug key):
     ```bash
     keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
     ```
   - **Release keystore**:
     ```bash
     keytool -list -v -keystore /path/to/your-release.keystore -alias your_key_alias
     ```
     *(If using Play App Signing, use the App signing key certificate SHA-1 from Google Play Console → Setup → App integrity.)*
5. Create an Android OAuth client ID for your **debug** SHA-1 and another for your **release** SHA-1 (both with package `org.isoron.uhabits`).

## 4. Security & Privacy Notes

- **No secrets in repo:** Do not commit keystores, `google-services.json`, or OAuth client secrets.
- **Least privilege:** Only `https://www.googleapis.com/auth/drive.file` is requested.
- **F-Droid flavor:** The `fdroid` flavor excludes Google Play Services, WorkManager, and the `INTERNET` permission; manual CSV export remains unchanged.
