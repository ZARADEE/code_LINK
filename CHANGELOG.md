# 版本记录

## Unreleased — 2026-12-17

- Pin Apple CI to the explicit `macos-15-intel` pool after repeated ARM runner allocation failures. Retain both Mac architectures and universal iOS simulator packages; add shared architecture/Xcode/SDK/runtime preflight, diagnostic reports and regression checks before compilation.
- Pin and checksum the official XcodeGen binary instead of compiling via unsupported Intel Homebrew. Resolve simulator containers before app launch, allow one bounded read-only timeout retry, and retain strict pairing and fresh terminal rendering assertions.
- Refresh each Apple simulator's pairing invitation after cold boot, preventing the iPad test from reusing a code that expired while both devices started. Preserve the ten-minute pairing lifetime and certificate pinning; cover refresh and certificate failures in regression checks.
- Add an Android connection policy separate from the attempted and active transport. Automatic defaults to Remote → USB → LAN → Bluetooth, with editable order and per-transport exclusions; fixed choices persist across retries and restarts.
- Bound each connection attempt through the first authenticated state snapshot. Fall back on failure, skip missing prerequisites, wake retries on network/USB events and keep healthy connections stable. Certificate and authorization failures stop automatic attempts; explicit Disconnect remains paused across relaunches.
- Prepare the Windows remote endpoint at startup, migrate the old default once, retain explicit disables and retry temporary native startup failures. Desktop reconnect respects the last reported mobile selection and repairs the workspace tile action.
- Synchronize public remote addressing over authenticated existing pairings, preserve a separate LAN address, replace misleading offline labels with connection progress, and persist phone/tablet types for matching icons.
- Add connection-policy JVM regression and a physical-phone acceptance runner. Document the source update in both READMEs; release downloads remain at 2.1.0. Physical validation details are recorded in [connection policy acceptance](research/connection-policy-acceptance.json) and [reconnection acceptance](research/reconnect-acceptance.json).

## 2.1.0 — 2026-12-13

- Rebuild the Windows and Android home, workspace, device, message and settings screens around the reviewed HTML design while preserving terminal control, pairing, authorization and A/B reminders.
- Add paired-device shortcuts, a fixed home artwork area and a compact desktop workspace. Start in a normally sized window; loading either the painting or animated GIF preserves its size.
- Restore all four Android connection choices, with invitation input/paste and Bluetooth device selection. Allow explicit fresh invitations to repair outdated device credentials.
- Keep phone Home within one screen; use two panes on wide tablets, fit the keyboard composer and retain per-terminal drafts across rotation and full screen.
- Derive mobile status counts from actual terminal state and recognize Codex activity beside a sidebar. Remove the three desktop summary tiles.
- Validate tablet landscape, input/output, draft retention and Remote relay round trips on physical Android devices. Package Chinese and English Windows/Android clients with the existing Android signing identity.

## 2.0.0 — 2026-11-23

The PC is now an internet-accessible terminal host for Android phones and tablets. Windows and Android include the remote transport in their downloadable packages; USB, Bluetooth and LAN remain available.

- Rewrite the bilingual README, installation guides and website around the complete 2.0 workflow; align application versions, downloads and release metadata.
- Add a landscape full-screen terminal with return, input and latest-output controls. Clear obsolete Android authorization/question reminders and system notifications when the PC reports that work has resumed; retain unresolved requests through unknown/offline states.
- Forward Android taps to matching Windows Terminal text cells, with control and stale-content checks. Recognize the full-screen `New activity · ↓ Back to bottom · esc` prompt from the latest-output shortcut, and validate swipes and clicks on an Android 16 phone over cellular data.
- Add Android terminal swipes, a local history mode that preserves reading position, and a back-to-latest control. Synchronize existing Windows Terminal history scrollbars and full-screen mouse-wheel input with a separate visible-viewport snapshot; retain controller authorization for desktop scrolling.
- Embed iroh 1.5.0 in Windows x64 and Android ARM64; keep the PC as the server, with direct connections and free public relay fallback.
- Add remote QR pairing, protected persistent endpoint identities, network-change recovery, and an explicit desktop remote-access switch. Retain USB, Bluetooth and LAN.
- Use a separate 256-bit, 10-minute remote invitation; preserve TLS certificate pinning, device authorization, revocation, and host-only administrative actions.
- Verify physical PAD input over a phone hotspot while Windows stays on campus networking, and completion notifications after unplugging USB and turning the screen off. Overnight stability remains pending.
- Reuse an existing Windows Rust/MSVC toolchain without modifying it; add verified Android native inputs and packaged dependency notices. See [remote design and acceptance](docs/REMOTE.md).

## v1.4.1 — 2026-11-16

- Complete the existing Windows and Android Bluetooth connection flow: expose Bluetooth in the connection dialog and expand the existing desktop pairing section.
- Resume device selection after Nearby devices permission is granted, resume scanning after camera permission is granted, and provide settings links when permission or system pairing is missing.
- Preserve the Bluetooth transport when importing pairing information, while accepting older USB and LAN invitations.
- Show authenticated Bluetooth devices separately from the overall online count, and clarify that Bluetooth pairing does not require USB.
- Add bilingual desktop wizard checks to the isolated Windows package test.

## v1.4.0 — 2026-11-15

- Windows English and Chinese packages now include the .NET Desktop Runtime.
- Guided USB pairing shows progress, online-device count and actionable errors in the connection window.
- USB setup now waits for the Android app to authenticate the current attempt before reporting success; the pairing QR code can be refreshed.
- Android uses a terminal list/detail flow on narrow phone windows and two panes on tablets with enough space. Rotation and window resizing preserve per-terminal input drafts.
- Phone keyboard layouts keep input and Send visible; terminal shortcuts scroll horizontally and settings dialogs scroll vertically.
- Windows packages use a fresh publish manifest to exclude stale runtime files and machine state.
- English and Chinese introductions explain the target user, concrete workflows and platform boundaries; the site adds a complete workflow guide.
- Apple CI uses isolated, headless simulators while preserving real iPhone/iPad pairing and terminal checks.


## 1.3.0 · 2026-11-14

- Windows 与 Android 新增英文发布包，覆盖界面、通知、设置、错误提示与 CLI 帮助；所有应用包名标注 `zh-CN` 或 `en`。
- 两种 Android 语言包沿用相同签名和应用 ID；蓝牙设置兼容旧值，授权失效使用稳定错误码。
- 新增 `if_want_learn.md`，解释技术栈、消息流程、核心模块、语言构建与二次开发注意事项。

- 新增 macOS SwiftUI 客户端，支持 Apple silicon 与 Intel，内含 .NET 运行时。
- macOS 使用原生 zsh PTY，可创建终端与 Codex 会话、配对移动设备和分配控制权。
- 新增 iPhone / iPad SwiftUI 客户端，提供二维码配对、证书固定 TLS、终端输入输出、审批、问题回答和 A/B 提醒。
- Apple 凭据存入 Keychain；iOS 进入后台后暂停连接，回到前台重新连接，操作不会自动重放。
- 增加 Apple 编译、协议与提醒行为检查、真实 PTY / TLS / iOS 模拟器联通验证。
- 发布 macOS 应用、iOS 模拟器包、未签名真机归档与 Xcode 源码工程。当前没有 Apple Developer 账号，不提供公证、签名 IPA 或 TestFlight。

## 1.2.0 · 2026-11-13

- Android 前台服务持续接收本地终端状态与输出，页面退到后台或回收后继续连接。
- A 组逐个完成、B 组全部完成时发送系统横幅，支持点击通知返回。
- 增加后台与通知设置入口，显示横幅、勿扰和电池优化状态。
- 验证 USB 后台、熄屏通知和解锁后的完整输出恢复。

## 1.1.1 · 2026-11-13

- B 组完成卡片支持逐个确认，最后一个已读时自动清除组标签及系统通知。
- 已读状态在 App 重启后保留。

## 1.1.0 · 2026-11-13

- A/B 标签分组、默认 B、终端重命名和待处理红点。
- 平板同步完整扫描目录，支持主动打开尚未映射的终端。

## 早期开发

Windows 原生托盘面板、窗口扫描与映射、移动端输入、USB / 蓝牙传输，以及 Codex 结构化授权。细节见[开发记录](docs/development-status.md)。
