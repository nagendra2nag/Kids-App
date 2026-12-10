# Kids App Guardian — Architecture, Security, Testing & Play Store Deployment

## 1. Proposed Android Architecture

Kids App Guardian follows **Clean MVVM** with reactive Kotlin Coroutines & StateFlow:

- **UI Layer (Jetpack Compose + Material 3)**
  - `ParentOnboardingScreen`: First-time parent profile registration, salted PIN creation, recovery question setup, and biometric capability check.
  - `ChildLauncherScreen`: Child/teen launcher displaying approved apps in an adaptive grid and restricted apps separately with lock badges. Never exposes Parent PIN or recovery info.
  - `ParentDashboardScreen` (`OverviewTab`, `AppsManagementTab`, `AccessHistoryTab`, `SecuritySettingsTab`, `ScheduleAndLimitsSheet`): Protected behind `BiometricPrompt` / Parent PIN and automatically locked when backgrounded (`ON_STOP`) or exiting to Child Mode.
  - `AppBlockActivity`: Dedicated `FragmentActivity` lock screen (`launchMode="singleInstance"`, `excludeFromRecents="true"`, `BackHandler` returning to Home) triggered when a restricted app is opened.
- **Domain & Policy Layer**
  - `AppRestrictionEvaluator`: Pure policy engine evaluating parent approval, restricted status, settings tamper protection, one-time unlock tokens, temporary grants, weekday/time schedules, and daily usage limits.
- **Security & Authentication Layer**
  - `BiometricAuthenticator`: Wraps `androidx.biometric.BiometricPrompt` (`BIOMETRIC_STRONG | BIOMETRIC_WEAK`) with PIN fallback. **Zero biometric data is ever collected or stored.**
  - `PinHasher`: Salted `PBKDF2WithHmacSHA256` (120,000 iterations, 16-byte `SecureRandom` salt) with constant-time verification.
  - `KeystoreCrypto` & `SecureParentPrefs`: Encrypts sensitive credentials and configuration into `DataStore<Preferences>` using an `AndroidKeyStore` AES-256-GCM key, with brute-force PIN lockout (30s after 5 failures, 120s after 10 failures).
- **Data & App Discovery Layer**
  - `GuardianDatabase` (Room + KSP): Persists `ManagedAppEntity` (rules, schedules, daily limits, temp unlock timestamps) and `AccessEventEntity` (chronological block/unlock/expiry history).
  - `InstalledAppsRepository`: Discovers launchable apps via `PackageManager.queryIntentActivities` using scoped `<queries>`.
- **Monitoring & Enforcement Layer**
  - `AppGuardianAccessibilityService`: Real-time `TYPE_WINDOW_STATE_CHANGED` package detector (`android:canRetrieveWindowContent="false"`).
  - `GuardianMonitorService`: `specialUse` foreground service handling screen-unlock (`ACTION_USER_PRESENT`), automatic temporary-grant expiration, and `UsageStatsManager` fallback polling.
  - `GuardianBootReceiver`: Restores protection and expires stale grants on `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`.

---

## 2. Required Permissions & Rationale

| Permission / Declaration | Purpose | Grant Model |
| :--- | :--- | :--- |
| `<queries>` (`ACTION_MAIN` + `CATEGORY_LAUNCHER`) | Discovers launchable apps without `QUERY_ALL_PACKAGES` | Manifest static filter |
| `BIND_ACCESSIBILITY_SERVICE` | Real-time foreground app launch detection for lock enforcement | Explicit Parent Consent + Disclosure + Android Settings |
| `PACKAGE_USAGE_STATS` | Daily usage minutes for time limits & fallback monitoring | Explicit Parent Grant in Usage Access Settings |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE` | Keeps temporary-grant expiration and unlock checks active | Manifest + `specialUse` property |
| `POST_NOTIFICATIONS` | Displays persistent protection status notification (Android 13+) | Runtime permission prompt |
| `RECEIVE_BOOT_COMPLETED` | Re-arms monitoring and expires stale unlocks after reboot | Install-time permission |

---

## 3. Technical Limitations & Possible Bypass Methods

Kids App Guardian enforces strong application-layer parental controls on standard consumer Android devices, **not** kernel/enterprise MDM lockdown:

1. **Android Safe Mode**: Booting into Safe Mode disables third-party `AccessibilityService` and foreground services.
2. **ADB / Developer Options**: A user with USB debugging (`adb`) access could uninstall or disable services via computer.
3. **Aggressive OEM Battery Killers**: Some OEM ROMs aggressively stop background services unless Kids App Guardian is exempted from battery optimization.
4. **Revoking Accessibility / Usage Access**: Mitigated by enabling **Protect Device Settings** (blocks `com.android.settings` and Package Installer while active), though a full Device Owner (`DevicePolicyManager`) provisioning would be required to prevent uninstallation entirely at OS level.
5. **Multi-User / Guest Profiles**: Secondary Android user profiles run isolated app data unless restricted via system Family Link / Device Owner controls.

---

## 4. Google Play Policy Compliance

- **AccessibilityService Policy**: Includes a prominent in-app `AccessibilityDisclosureDialog` before navigating to Settings, explicitly states why the service is used, sets `android:canRetrieveWindowContent="false"`, and collects zero screen text, keystrokes, or personal data. Declare under *"Parental control / Accessibility"* in Play Console App Content.
- **Package Visibility**: Avoids `QUERY_ALL_PACKAGES` by using scoped `<queries>` for `CATEGORY_LAUNCHER` apps.
- **Foreground Service Policy (Android 14+)**: Uses `foregroundServiceType="specialUse"` with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE="parental_control_app_lock"`.
- **Backup Disabled (`android:allowBackup="false"`)**: Prevents ADB/cloud backup extraction of parent security settings.
- **App Metadata**: Title `"Kids App Guardian"` is 17 characters, free of emojis, all-caps, and promotional buzzwords.

---

## 5. Testing Instructions

### Automated Local JVM & Robolectric Tests
Run all policy, security, Room persistence, and Compose UI tests:
```bash
./gradlew :app:testDebugUnitTest
```
Included test suites:
- `AppRestrictionEvaluatorTest`: Verifies approved/restricted rules, temporary grant lifecycle, schedule windows, daily limits, and Settings tamper protection.
- `SecurityAndPersistenceTest`: Verifies PBKDF2-HMAC-SHA256 hashing, brute-force cooldown lockout, recovery answers, Room persistence, and automatic temp-unlock expiration logging.
- `ExampleRobolectricTest`: Verifies resource configuration, Parent Onboarding registration flow, and Child Launcher separation of approved vs. locked apps.

### Manual Device / Emulator Verification
1. Complete Parent Onboarding (Name, 4–8 digit PIN, Recovery Q&A, Biometric toggle).
2. Switch to **Parent Dashboard -> Overview** and enable **Real-Time App Lock (Accessibility)** after reviewing the disclosure dialog, plus **Grant Usage Access**.
3. Open **Apps**, toggle a target app (e.g., Chrome or YouTube) to **Restricted**, and optionally set a schedule or daily limit.
4. Tap **Child Mode** (or background and reopen the app) to confirm Parent Dashboard auto-locks.
5. Attempt to open the restricted app from the device Home screen or Child Safe Launcher -> verify `AppBlockActivity` appears and requires BiometricPrompt or Parent PIN.
6. Grant a **15m** temporary unlock -> verify access works and automatically re-locks when revoked or expired.

---

## 6. Signed Android App Bundle (AAB) Preparation for Google Play Store

1. **Generate Upload Keystore (one-time, keep offline & backed up)**:
   ```bash
   keytool -genkeypair -v -keystore my-upload-key.jks -alias upload \
     -keyalg RSA -keysize 2048 -validity 10000
   ```
2. **Configure Signing Environment Variables (do NOT commit secrets to Git)**:
   ```bash
   export KEYSTORE_PATH="/secure/path/my-upload-key.jks"
   export STORE_PASSWORD="your-keystore-password"
   export KEY_PASSWORD="your-key-password"
   ```
3. **Update `versionCode` and `versionName`** in `app/build.gradle.kts` before each release.
4. **Build the Signed Release AAB**:
   ```bash
   ./gradlew :app:bundleRelease
   ```
   Output bundle location: `app/build/outputs/bundle/release/app-release.aab`.
5. **Verify AAB Signature**:
   ```bash
   jarsigner -verify -verbose -certs app/build/outputs/bundle/release/app-release.aab
   ```
6. **Play Console Pre-Submission Checklist**:
   - Enroll in **Play App Signing**.
   - Complete **Accessibility API Declaration** (explain parental app-launch enforcement & zero data collection) and attach a short screen-recording demo showing the in-app disclosure + lock screen flow.
   - Complete **Foreground Service (`specialUse`) Declaration** (`parental_control_app_lock`).
   - Complete **Data Safety** form (all data stored locally on-device; zero third-party data sharing).
