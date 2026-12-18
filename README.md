<p align="center"><img src="docs/assets/logo.png" width="72" alt="Code Link icon"></p>
<h1 align="center">Code Link 2.1</h1>
<p align="center"><strong>Keep tasks on your PC. Follow and control them from your phone or tablet.</strong></p>
<p align="center">Internet remote access · Landscape terminal · Swipes and taps · Codex approvals · Individual or batch alerts</p>
<p align="center"><strong>English</strong> · <a href="README.zh-CN.md">简体中文</a></p>
<p align="center">
<a href="https://github.com/ZARADEE/code_LINK/releases/latest"><img src="https://img.shields.io/github/v/release/ZARADEE/code_LINK?label=release&amp;color=52745b" alt="Latest release"></a>
<a href="https://github.com/ZARADEE/code_LINK/actions/workflows/ci.yml"><img src="https://github.com/ZARADEE/code_LINK/actions/workflows/ci.yml/badge.svg" alt="Build and checks"></a>
<a href="LICENSE"><img src="https://img.shields.io/badge/code-MIT-52745b" alt="MIT code license"></a>
</p>
<p align="center"><a href="#choose-your-devices">Downloads</a> · <a href="#get-started">Get started</a> · <a href="#your-terminal-within-reach">Terminal controls</a> · <a href="#ab-completion-reminders">A/B alerts</a> · <a href="#troubleshooting">FAQ</a> · <a href="https://zaradee.github.io/code_LINK/en.html">Website</a></p>

![Code Link 2.1 actual Windows and Android phone home screens](docs/assets/ui-2.1-overview.png)

**See the current UI.** Desktop home, phone workspace, terminal input and tablet split view, captured from running 2.1 clients. [Watch the UI tour](https://zaradee.github.io/code_LINK/en.html#screenshots) · [Full-resolution captures and scope](docs/UI-SHOWCASE.md)

Code Link connects Windows terminals to your Android phone or tablet. Builds, tests and Codex keep running on your own computer while you read output, send input, respond to approvals and receive completion alerts away from the desk.

Connect to your own PC over the internet. Install Code Link on both devices; no rented server, paid plan or mobile VPN is needed. iroh attempts an encrypted direct connection and falls back to a free public relay when necessary. USB, Bluetooth and LAN remain available. [Changelog](CHANGELOG.md)

## What you can do

| While the PC works… | On your phone or tablet |
| --- | --- |
| A build or test continues after you leave | Follow its terminal over cellular data or another Wi-Fi network |
| Codex needs a decision | Answer the terminal prompt, or use structured cards with `clink codex` |
| You need earlier output | Swipe to scroll the PC or browse locally; tap Back to bottom to return |
| Terminal text is small on a phone | Open Full screen for landscape viewing, then return to the same session and draft |
| Several jobs run in parallel | Name and group terminals; receive individual or batch completion alerts |
| You handle an approval on the PC | Its mobile badge, banner and system notification clear when the new state arrives |

![Code Link 2.1 desktop, phone and tablet UI tour](docs/assets/ui-2.1-tour.gif)

*December 13, 2026. An edited tour of real Chinese 2.1 client screenshots, about 23 seconds; private desktop terminal contents are blurred. For a continuous operation recording, see the [archived 2.0 remote demo](docs/REMOTE-DEMO.md).*

## Choose your devices

| Platform | Downloads | Requirements and scope |
| --- | --- | --- |
| **Windows** | **[English ZIP](https://github.com/ZARADEE/code_LINK/releases/download/v2.1.0/CodeLink-Windows-v2.1.0-en.zip)** · [简体中文](https://github.com/ZARADEE/code_LINK/releases/download/v2.1.0/CodeLink-Windows-v2.1.0-zh-CN.zip) | x64; .NET 10 Desktop Runtime included. Extract everything and run `CodeLink.exe` |
| **Android** | **[English APK](https://github.com/ZARADEE/code_LINK/releases/download/v2.1.0/CodeLink-Android-v2.1.0-en.apk)** · [简体中文](https://github.com/ZARADEE/code_LINK/releases/download/v2.1.0/CodeLink-Android-v2.1.0-zh-CN.apk) | Android 9+, ARM64. Phones and tablets supported |
| macOS · 2.0.0 | [Apple silicon](https://github.com/ZARADEE/code_LINK/releases/download/v2.0.0/CodeLink-macOS-AppleSilicon-v2.0.0-en.zip) · [Intel](https://github.com/ZARADEE/code_LINK/releases/download/v2.0.0/CodeLink-macOS-Intel-v2.0.0-en.zip) | macOS 14+; English UI, managed sessions over LAN |
| iPhone / iPad | [Apple setup guide](docs/APPLE.md) | iOS / iPadOS 17+ developer preview; simulator or personal Xcode signing, LAN connection |

Windows + Android is the main setup validated on physical devices. Apple builds and simulator connections are checked in CI; Apple clients do not yet include iroh remote access or Windows window swipes and taps. iOS pauses its connection in the background. Mac apps are ad-hoc signed and not notarized; using the Mac app does not require iPhone signing.

Windows and Android files and checksums are in the [v2.1.0 release](https://github.com/ZARADEE/code_LINK/releases/tag/v2.1.0). Upgrading from 1.x: install the official APK over the existing app; close Code Link before replacing Windows files and preserve its `state` directory. Chinese and English APKs share the application identity and signing certificate. [Installation and upgrades](docs/INSTALL.en.md)

## Get started

Install both apps. Keep the PC online, awake and running Code Link.

**Using a source checkout on Windows?** Double-click [`Start-CodeLink.cmd`](Start-CodeLink.cmd) at the repository root. It uses the local release package, or downloads the matching Windows release, verifies its SHA-256, extracts it and starts the app. The initial download needs internet access. [Launcher and repository layout](docs/REPOSITORY-LAYOUT.md)

### Connect over the internet

1. In Windows, open **Pair device**, enable remote access and wait for the endpoint to be ready.
2. On Android Home, choose **Connect a new computer → Remote**. Scan the remote QR code, or paste the invitation link and tap **Connect**.
3. Choose a terminal on Android, or select a terminal and online device in Windows and choose **Share with device**.
4. Switch the phone to cellular data, a hotspot or another Wi-Fi network. Send `echo hello` to a test terminal and check the returned output.
5. For background alerts, open **Settings → Background & alerts** on Android and allow notifications and background operation.

The initial invitation expires after 10 minutes and can be refreshed. Paired devices reconnect with stored credentials. Internet mode requires no USB debugging or cable. [Remote setup and design](docs/REMOTE.md)

### Automatic and fixed connections · source update

Windows prepares the enabled connection entrances when Code Link starts. On Android, **Connection methods → Automatic** tries **Remote → USB → LAN → Bluetooth**, skipping unavailable transports. Change the order or exclude a transport under **Settings → Automatic connection order**. Each attempt has a deadline; a failed attempt advances to the next option. A successful connection stays on its current transport until it disconnects.

Choose **Remote**, **USB**, **LAN** or **Bluetooth** to fix the connection to that transport. Startup, quick reconnect and retries keep that choice until you change it. **Connection details** shows the policy, current transport and attempt results. Explicit Disconnect pauses automatic connection across app relaunches; tap Connect to resume.

Existing USB or Bluetooth pairings learn public remote addressing data over an authenticated connection. Phone/tablet icons update when the device connects with the new Android build. The changes are available in source and local builds; the downloadable release remains 2.1.0. [Policy and verification](docs/REMOTE.md#automatic-connection-policy)

### Connect nearby

| Transport | Setup | Typical use |
| --- | --- | --- |
| USB | Enable USB debugging, attach a data cable, unlock and authorize the PC, then choose Connect over USB in Windows | Desk use, charging and initial debugging |
| Bluetooth | Pair in system settings, choose Bluetooth in Code Link, scan or paste the invitation, allow Nearby devices and choose the PC | Nearby access without prior USB pairing or PAN |
| LAN | Enable LAN access in Windows and scan or enter connection details; TCP connectivity is required | A reachable local network |

USB and Bluetooth retain their local connection paths. Use internet mode when campus isolation or carrier NAT prevents direct local access. [Detailed installation steps](docs/INSTALL.en.md)

## Your terminal, within reach

Connect existing PowerShell, Command Prompt, Windows Terminal and Codex windows. Phones use separate list and detail screens; larger tablets show both panes. Names and A/B groups are saved on the mobile device. Reconnect from Home; rotation and leaving full screen preserve the selected terminal and its draft.

| Control | Behavior |
| --- | --- |
| Swipe down / up | Read earlier / later output. Swipe: scroll PC also moves the computer's viewport |
| Swipe: browse locally | Read synchronized text without changing the PC; new output preserves your reading position |
| Tap terminal content | Send a short tap to the corresponding text cell in a terminal that supports mouse input |
| Back to latest | Return ordinary history to its bottom; activate a visible Back to bottom / Back to latest control |
| Full screen, top right | Expand the terminal in landscape. Use Input when needed; top-left Back or system Back restores the previous layout |
| Text and shortcuts | Send text, Enter, Esc, Tab, arrows or Ctrl+C |

PC scrolling and taps support a **single Windows Terminal pane** and require control permission. Full-screen programs must support mouse interaction and have a restored PC window. Swipes, long presses and local browsing do not send clicks. A changed text line rejects a stale tap and asks you to retry.

Mappings follow Windows Terminal's **active tab**. Use separate windows to monitor tasks independently. External capture synchronizes text and spacing rather than full colors or graphical cursor effects, with approximately 120,000 characters of cache. Duplicate titles, higher-privilege targets or unsupported console interfaces can prevent input; the app reports the reason.

<details>
<summary><strong>Managed terminals and structured Codex sessions</strong></summary>

Run these from the extracted application directory:

```powershell
.\clink.exe terminal --cwd D:\project --name Project --new-window
.\clink.exe codex --cwd D:\project --name Assistant --new-window
.\clink.exe scan
```

`terminal` uses a real PTY with up to 5,000 lines in its terminal view. `codex` connects to the local Codex app-server for structured approvals, questions and turn events. Existing Codex windows can also be mapped directly and operated with text and shortcuts.

</details>

## A/B completion reminders

| Group | When it alerts | How it clears |
| --- | --- | --- |
| A · Individual | Each task completes | Read that terminal's reminder |
| B · Batch, the default | Every participating task in the current round succeeds | Read all participating terminals, or acknowledge the batch |

Idle terminals that never started do not block a B round. Failure, interruption, disconnection and unknown status do not count as success. Approvals and questions alert immediately in either group. Resolving them on the PC clears their mobile attention reminders after synchronization; marking a reminder as read does not authorize execution.

![Actual 2.1 phone states: pending requests 1 to 0, B completion 0/4 to 1/4](docs/assets/ui-2.1-reminders.png)

Completion detection depends on the source: finite managed commands use exit status, `clink codex` uses turn events, and existing windows use supported screen markers. Unrecognized output stays unknown; silence alone never means success.

## Background connection

Android's foreground service owns the connection and reminders. Allow notifications, banners and background operation to receive alerts in another app or with the screen off. Do Not Disturb and manufacturer battery restrictions still apply. PC tasks continue during a disconnection; reconnecting restores current state without replaying unconfirmed input.

A direct iroh connection runs **over the internet between your devices**, without requiring Bluetooth range or a shared Wi-Fi network. When direct access fails, a public relay forwards encrypted traffic while your PC manages the terminal and task. Public relays are free, shared and rate-limited, with no availability guarantee.

Physical checks cover a phone on cellular data and a tablet on a hotspot connecting to a PC on campus Wi-Fi: input, swipes, taps, landscape viewing and resolved reminders passed. The tablet also received a completion alert unplugged and with its screen off. Overnight, eight-hour remote reliability and cross-carrier battery tests remain on the [roadmap](docs/ROADMAP.md). [Remote results](research/remote-acceptance.json) · [Phone controls](research/phone-terminal-acceptance.json) · [Full screen and reminders](research/phone-ui-acceptance.json)

## Troubleshooting

| Question | Answer |
| --- | --- |
| Do I need to pay or rent a server? | This version uses your PC and free public relays. Both devices need internet access |
| Can the phone run only Code Link? | Yes. Internet mode requires no separate VPN, proxy or USB debugging |
| Can I connect while the PC sleeps? | No. Keep it awake, online and running Code Link |
| Terminal text is too small | Use Full screen for landscape viewing; returning preserves the session and draft |
| Swipes or taps do not affect the PC | Check control permission, PC scrolling mode and a single Windows Terminal pane; full-screen programs must support mouse input |
| USB cannot find the device | Unlock it, authorize USB debugging and check the data cable and port. [USB setup](docs/INSTALL.en.md#usb) |
| No completion alert | Check notifications, background access, A/B grouping and a supported completion signal |
| Does iPhone have the same remote mode? | Apple currently uses LAN; iOS requires personal signing and pauses in the background. [Apple guide](docs/APPLE.md) |

<a id="macos-and-ios"></a>
Mobile workspace counts follow actual terminal states: pending requests, running terminals and completed B terminals out of the current B total. Batch notifications still follow the participation rules above.

## Documentation and contributing

- [Install and upgrade](docs/INSTALL.en.md) · [Remote design](docs/REMOTE.md) · [macOS and iOS](docs/APPLE.md)
- [Build from source](docs/BUILDING.md) · [Implementation](docs/implementation.zh-CN.md) · [Code tour](docs/DEVELOPMENT.zh-CN.md)
- [Changelog](CHANGELOG.md) · [Development record](docs/development-status.md) · [Roadmap](docs/ROADMAP.md)
- [Report a bug](https://github.com/ZARADEE/code_LINK/issues/new/choose) · [Ask a question](https://github.com/ZARADEE/code_LINK/discussions) · [Contributing](CONTRIBUTING.md)

Device reports are welcome: include your model, transport and reproducible steps. Code is [MIT licensed](LICENSE); artwork and dependencies have their own [asset notes](assets/README.md) and [third-party notices](THIRD_PARTY_NOTICES.md).

*Windows / Android visuals above use actual 2.1 captures from December 13, 2026. [Sources and verification scope](docs/UI-SHOWCASE.md).*

## Iteration overview

| Version | Main changes | Record |
| --- | --- | --- |
| Connection policy · 2026-12-17 · unreleased | Ordered automatic fallback, persistent fixed transports, remote startup recovery, connection state and phone/tablet icons | [Changelog](CHANGELOG.md) · [Phone acceptance](research/connection-policy-acceptance.json) |
| Apple CI repair · 2026-12-17 · unreleased | Explicit Intel runner, both Mac package architectures, early SDK/simulator checks and retained diagnostics | [Build and verification](docs/APPLE.md#build-and-verification) |
| Kotlin migration · 2026-12-16 · unreleased | Migrate all 15 Android application classes to Kotlin; verify in-place upgrade, JNI, Remote input, drafts and background recovery on Android 16; fix competing ADB test servers | [Migration and device checks](docs/android-kotlin-migration-status.zh-CN.md) |
| 2.1 showcase · 2026-12-13 | Refresh desktop, phone and tablet captures; retain the overview, GIF and video presentation | [Showcase](docs/UI-SHOWCASE.md) |
| 2.1.0 · 2026-12-13 | Windows and Android home/workspace redesign; device connection flows, tablet landscape, live status counts and stable startup sizing | [Changelog](CHANGELOG.md#210--2026-12-13) · [Physical-device checks](design/ui-review/README.md) |
| 2.0.0 · 2026-11-23 | Internet remote access, terminal swipes and taps, landscape full screen, resolved approval cleanup | [Changelog](CHANGELOG.md#200--2026-11-23) |
| 1.4.1 · 2026-11-16 | Bluetooth onboarding and permissions | [Changelog](CHANGELOG.md#v141--2026-11-16) |
| 1.4.0 · 2026-11-15 | USB pairing, bundled runtimes and adaptive phone/tablet layouts | [Changelog](CHANGELOG.md#v140--2026-11-15) |
| 1.3.0 · 2026-11-14 | English and Chinese packages; Apple clients | [Changelog](CHANGELOG.md#130--2026-11-14) |
| 1.2.0 · 2026-11-13 | Android background connections and A/B completion notifications | [Changelog](CHANGELOG.md#120--2026-11-13) |
