# Repository layout

Double-click **Start-CodeLink.cmd** at the repository root to start the Windows app. The script uses the Windows package matching the repository version, verifies its SHA-256 and extracts it into `dist/windows/zh-CN/`. If the package is absent, it downloads that version from this repository's GitHub Releases. The runtime is included. `Start-CodeLink.cmd -Language en` selects English.

The desktop starts its own host. Keep the desktop tray app and the PC online while using the phone. Run `powershell -NoProfile -File scripts/start-desktop.ps1 -CheckOnly` to check the local installation without opening the app. Pairing data stays in the extracted app's `state` directory; preserve it during upgrades.

| Directory | Contents |
| --- | --- |
| `desktop/`, `android/`, `apple/`, `native/` | Application source and native transport |
| `docs/` | Installation, implementation and development guides |
| `docs/assets/` | Public screenshots, demonstrations and image provenance |
| `assets/` | Generated application artwork |
| `assets/source/` | Original artwork used by `scripts/prepare-assets.py` |
| `scripts/` | Build, verification, packaging and launch scripts |
| `research/` | Public, sanitized acceptance records |
| `site/` | Project website |
| `dist/` | Local builds and downloaded release packages, ignored by Git |
| `.tools/` | Local development tools, ignored by Git |
| `.local/` | Browser downloads, drafts, private logs and raw recordings, ignored by Git |

The Chinese code walkthrough is [DEVELOPMENT.zh-CN.md](DEVELOPMENT.zh-CN.md). The [build guide](BUILDING.md) lists development dependencies. Public assets and source files should not contain pairing invitations, device credentials, private terminal titles or raw browser downloads.
