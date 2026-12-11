# AI Pulse 4.0 — personal Android usage monitor

A native Android app and home-screen widget for Claude Code and Codex usage. No ads, paid backend, external analytics, or invented quota values. This is an original prototype, not an official Anthropic or OpenAI application.

## 1. Build the APK on GitHub (no Android Studio)

This ZIP is source code, not an APK. The Android SDK is not available in the environment that created this project. No Android build or device test has been performed yet.

1. Create your own **private** repository on GitHub, e.g. `ai-pulse`.
2. Extract the project. Upload the contents of `AI-Pulse-v4` to the root of the repository, including `.github/workflows/build.yml`. Using Git on a computer is the most reliable method for preserving hidden directories; alternatively, create the workflow file explicitly in GitHub's web UI if the browser upload skips it.
3. Open **Actions > Build AI Pulse APK > Run workflow** (on the main branch). A push to main/master also starts a build.
4. When the run succeeds, download the `AI-Pulse-APK` artifact at the bottom of the run page. Unzip the artifact; it contains `AI-Pulse.apk`.
5. Install the APK on Android 8 or newer, allowing installation from your browser or file manager when prompted. Android may show a sideload warning. The APK is a debug build signed by the build environment, not a Play Store release. Later builds may have different debug signing keys; to update in place reliably, configure a persistent private release keystore first (never commit it).

If using Git on a PC, run these commands inside the extracted `AI-Pulse-v4` directory (replace the URL with your own repository):

```sh
git init
git add .
git commit -m "Initial AI Pulse app"
git branch -M main
git remote add origin https://github.com/YOUR-USERNAME/ai-pulse.git
git push -u origin main
```

GitHub Actions availability and free-minute quotas depend on the account. The build workflow verifies the APK signature before publishing the artifact. Do not install an artifact from a repository you do not control.

## 2. Connect real usage data (one-time companion setup)

Android does not share the official Claude or ChatGPT app's login session with third-party apps. The mobile app deliberately does not request AI account passwords, OAuth tokens, or browser cookies. It can display a short-lived device authorization code if explicitly enabled. This version uses a companion on the PC where you already use the official coding CLIs. The PC must remain on and connected for fresh data; last known values remain visible with stale/error markers. A standalone phone-only login is **not implemented**. Version 4 adds companion-assisted Codex device authorization initiated from the phone.

Requirements: Python 3.10+, a recent signed-in Codex CLI, and a recent Claude Code CLI. Install and sign into each provider's official CLI normally. No Python packages required.

### Codex

From a terminal inside the project, run:

```sh
python companion/pulse.py serve
```

The companion prints a random pairing key (stored locally under `~/.ai-pulse/pairing.key`; keep it private). It calls the documented Codex App Server `account/rateLimits/read` every two minutes, using the existing CLI authentication. Only the 300-minute and 10,080-minute quota windows are displayed as session and weekly values. Different windows or missing values are not relabeled. API-key-only or unsupported accounts may not return subscription quotas. Your Codex subscription credentials never leave the computer via this companion. For personal/local use only; do not deploy as a hosted multi-user service.

### Claude Code

Claude Code's documented status-line input exposes rate-limit fields when available. In your existing `~/.claude/settings.json`, merge this setting (do not replace other settings). If you already have a status line, save it first; this example replaces that status line. Edit the absolute script path to match your machine.

```json
{
  "statusLine": {
    "type": "command",
    "command": "python /absolute/path/to/AI-Pulse/companion/pulse.py claude"
  }
}
```

On Windows, using forward slashes and quoting paths with spaces, for example:

```json
{
  "statusLine": {
    "type": "command",
    "command": "python \"C:/Users/YOUR-NAME/AI-Pulse/companion/pulse.py\" claude"
  }
}
```

Restart Claude Code. As its status line updates, the script reads only `rate_limits.five_hour` and `rate_limits.seven_day`, validates the percentages, and stores them with observation timestamps. It does not save prompts, files, tokens, or other status-line input. If the field is missing or the CLI is inactive, fresh usage cannot be guaranteed; use Claude's official `/usage` command for verification. If you don't want to replace your existing status line, integrate the capture function into your own status-line script instead.

### Private HTTPS connection to your phone

The companion binds only to `127.0.0.1:8765`. Do not expose this HTTP port to the public internet. The Android app requires HTTPS with standard certificate verification and a pairing key; it rejects redirects. One possible personal-use configuration is Tailscale on both devices, signed into your own tailnet. On your computer, enable HTTPS certificates in the Tailscale administration settings if prompted and run:

```sh
tailscale serve --bg http://127.0.0.1:8765
```

Use the HTTPS address printed by Tailscale (e.g. `https://your-pc.your-tailnet.ts.net`). Do not enable Tailscale Funnel, which would expose the endpoint publicly. Keep your tailnet access restricted to trusted devices. Tailscale is optional; an equivalent private HTTPS proxy works too. Verify the URL and key before saving. In the app, tap **Connect**, paste that URL and pairing key, and tap Save. Tap Refresh for a new snapshot. To disconnect, open Connect > Disconnect.

The pairing key is a separate companion credential (read-only unless Codex login is explicitly enabled), stored in Android app-private preferences with backup disabled. It is not an AI provider credential. This prototype does not implement Android Keystore encryption of that key. Rotate it by stopping the companion, deleting `~/.ai-pulse/pairing.key`, restarting, and entering the new key on the phone.

## 3. Six Claude accounts and other profiles

AI Pulse does not discover accounts logged into the Claude phone app. To display multiple accounts, each must have a separately authorized Claude Code status-line feed. Configure each existing, independently authorized CLI environment to use its own profile label, for example `work`, `personal`, or `account-3`:

```json
{
  "statusLine": {
    "type": "command",
    "command": "python /absolute/path/to/AI-Pulse-v4/companion/pulse.py claude --profile work"
  }
}
```

Repeat with a distinct label for each account, up to 59 Claude feeds and one Codex feed per companion. Profile labels are user-chosen, not verified identities. Do not reuse the same label for different accounts, or different labels for the same account. Only use accounts you are authorized to access and respect provider usage policies. The companion does not create accounts or automate account switching. It does not collect Google passwords, session cookies, or OAuth tokens. A Claude feed appears after its first valid observation. Remove an old profile by stopping its capture and deleting `~/.ai-pulse/claude-PROFILE.json` (or `claude.json` for the legacy default). Restarting the server is not required. Claude Code needs to produce a new status-line observation for the numbers to update. One Codex CLI login is supported.

## 4. Widget and app detector

Long-press the Samsung home screen > Widgets > AI Pulse > Add. The widget shows account-by-account 5-hour and 7-day remaining percentages, session reset countdowns and sync status. The scrollable account list supports all paired feeds, including six Claude accounts; resize vertically for more visible rows. Android 12+ receives narrow and wide responsive layouts; older versions choose based on widget width. In Widget & alert settings, choose all accounts, Claude only or Codex only. Email labels are hidden by default for privacy. To show them, open Widget & alert settings and enable Show email / account labels on home screen. The widget places each email on the left and the 5-hour remaining percentage on the right. Narrow widgets may truncate long addresses; enlarge the widget for more space. Tap the header to open the app, or Refresh to request a sync. Background refresh is scheduled every 15 minutes, subject to Android battery/network scheduling. Countdown labels update on widget renders, not every second. No fake replenishment is inferred after the reset time. Asterisks mark stale, errored or reset-due usage windows; a missing window shows --.

The dashboard counts supported installed AI apps and displays their installed icons and launch buttons. It checks a list of 13 known Android package IDs using targeted package visibility, not broad device inventory permission. Apps outside that list, other Android profiles, browser-only services, or package variants may not be detected. Installation does not imply login or subscription. Nothing about the installed app inventory is sent to the companion.

Optional usage notifications warn at 20%, 10% and 0% remaining when a fresh observation and known reset time are available. Android notification permission is needed. Alerts are deduplicated per account/window/reset and threshold. No account-switching automation is provided.

## 5. Current scope and checks

Implemented in source: supplied logo as launcher icon, dashboard and widget branding; native dark dashboard; multi-Claude profile feeds; one Codex feed; resizable account widget; widget alias privacy and provider filter; app detector and quick launch; cached usage, timestamps, manual/background sync; optional threshold alerts; HTTPS-only companion authentication; signed-debug-APK CI build workflow.

Added in 3.0: official provider sign-in shortcuts; Android Google account picker and manual email labels for paired feeds (not provider authentication); email and percentage rows in dashboard and widget; local SQLite usage history with 24-hour, 7-day and 30-day graphs; responsive two-column dashboard at 700dp+; narrow/wide scrollable widgets; native progress animations; upscaled original logo.

Not implemented: phone-only provider login, automatic discovery of Claude or ChatGPT sessions in other apps, multiple Codex feeds, model-specific quotas, persistent release signing or Play Store publication. Android compile/device tests and real-account end-to-end tests have not been performed. The companion remains necessary for current usage. Package IDs and actual widget layout need device verification.

Run companion unit tests:

```sh
cd companion
python -m unittest -v
```

Fourteen tests cover device-login response validation, mock sign-in success/cancellation, existing account preservation, identity checks, Claude CLI auth-state parsing, and supported windows, missing/invalid data, six distinct Claude feeds, credential field exclusion, and profile validation.

Provider references:
- https://learn.chatgpt.com/docs/app-server
- https://code.claude.com/docs/en/statusline
- https://code.claude.com/docs/en/legal-and-compliance
- https://developer.android.com/training/package-visibility/declaring
- https://tailscale.com/kb/1242/tailscale-serve

### Original logo asset

The exact supplied image is preserved in `branding/original-logo.jpg`. Launcher, dashboard and widget use a 1024 x 1024 PNG crop enlarged from the original pixels, with no redraw or recolor. Upsampling cannot restore missing original detail. Launchers may apply their own icon masks.

### Email labels and history
After pairing your distinct Claude feeds, open Accounts & official sign-in. For each feed choose a Google account from the Android account picker or enter its email manually. The labels remain local and are not verified account identities. You must match the correct email to each separately authorized feed. Opening the official sign-in website does not grant AI Pulse access to its session. The Codex device flow described below is a separate, supported authorization mechanism. Enable widget email labels if desired; anyone looking at your home screen may see those addresses. Usage history records distinct real observations in a local database and retains 30 days when new observations are recorded. No past usage is fabricated. Clear history from the history dialog. Android 8+ is the target; Samsung One UI, Pixel and other launcher/device compatibility remains untested. Widget animations and scheduling depend on the launcher and system.


## 6. Version 4 — supported sign-in and account detection

**Codex:** Run the updated companion on your own trusted computer:

```sh
python companion/pulse.py serve --allow-codex-login
```

Pair via private HTTPS as above. In AI Pulse, choose **Connect Codex account**, tap Start, then open the official authorization page and enter the displayed device code. Enable device authorization in your ChatGPT security settings if required. Only approve a code that you personally initiated; never share device codes. The official Codex App Server retains the credentials on the computer. The phone receives only the verification URL/code during the attempt, the sanitized sign-in state, reported account email and plan when available, and quotas. The code is not persisted by AI Pulse. Close the dialog to stop mobile polling; use Cancel pending sign-in to cancel the computer-side attempt. The companion cancels after ten minutes or provider expiration. The server refuses to start a new login when an existing ChatGPT login or another authentication method is detected. It does not sign you out or replace existing credentials. Manage account changes in the official CLI. Disable the login endpoint by restarting the companion without the flag. Any paired client can initiate a login when this option is enabled; keep pairing keys private and do not expose the service publicly.

Without the flag, the companion still uses `account/read` to detect the current Codex CLI authentication state, email and plan. It checks identity before and after the quota query. Known Codex emails take priority over manual labels. Codex history is separated by a hash of the reported email; older history stored under `codex-default` is not automatically migrated. Accounts without an email may still share the default feed ID; use one such account per companion. Email is sent only to the privately paired phone. Enable widget email labels only if you want that information visible on the home screen. Account metadata is a report from the CLI, not evidence that the Android ChatGPT app is logged in.

**Claude:** Anthropic's current policy does not permit third-party Claude subscription login or collection of Claude credentials/tokens. Use the official `claude auth login` on the computer. For each independently authorized CLI environment, optionally append `--check-auth` to its existing status-line command, e.g.:

```sh
python /absolute/path/to/AI-Pulse-v4/companion/pulse.py claude --profile work --check-auth
```

The optional check runs the official `claude auth status` in that environment on each status-line invocation (up to four seconds). It stores only a coarse authentication state and timestamp, not the raw CLI output. It may slow status-line rendering; omit the flag if needed. Signed-out or non-subscription status suppresses the quota snapshot. The status becomes unknown after 30 minutes without a fresh check. It does not check the identity of a concurrent running session, so maintain a separate stable profile for each authorized account and never reuse a profile across accounts. Claude emails remain local, user-assigned labels. Claude usage windows depend on the official status-line output; absent windows are not invented. Google account selection does not grant access to Claude subscription quotas.

**Default logo:** The exact uploaded JPEG is included byte-for-byte, and the previously supplied 1024px crop is used in the dashboard, widget, default launcher icons (including round icon), and Android 12+ native splash screen. Android launchers may mask the icon. No logo redesign was made.

**Verification:** Python unit tests (including mocked login flow), XML parse checks, Java syntax parse and ZIP integrity are local checks only. Neither an Android build nor live provider/device authorization has been tested in this environment. GitHub Actions compiles the APK. Android sandboxing still prevents accessing other apps' private login sessions. This version is not a phone-only solution and requires a paired computer for fresh provider usage.

Additional official references:
- https://learn.chatgpt.com/docs/app-server
- https://code.claude.com/docs/en/cli-reference
- https://code.claude.com/docs/en/legal-and-compliance
- https://developer.android.com/guide/components/fundamentals
