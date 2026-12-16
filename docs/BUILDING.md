# 从源码构建

Windows / Android 远程功能新增 Rust 通信库。准备原有工具后先运行 `./scripts/setup-remote.ps1`，再执行下方构建命令。工具链复用、NDK 校验和验收方法见 [远程连接方案](REMOTE.md)。已在本机复用 Rust 1.100.0；Android 新构建面向 ARM64。

构建环境为 Windows x64。v2.0.0 的便携包已经包含 .NET 桌面运行时，用户无需额外安装；修改源码则需要下列开发工具。

| 工具 | 用途 |
| --- | --- |
| [.NET SDK 10](https://dotnet.microsoft.com/en-us/download/dotnet/10.0) | Windows 桌面、代理和 CLI |
| JDK 21，确保 `java`、`javac`、`jar`、`keytool` 在 PATH | Android 编译与状态测试 |
| Python 3.11 或更新版本 | 下载工具、文档检查、真机脚本 |
| Git | 获取源码 |
| Node.js 22 或更新版本 | 终端手势测试与远程验收脚本 |
| Rust 1.100.0 stable + MSVC C++ 构建工具 | Windows / Android 远程通信库 |

编译器与 stdlib 的版本、下载地址和摘要固定在 `scripts/setup-tools.py`。本地 D8 8.6.2-dev 支持 Kotlin 2.0；兼容依据与迁移实测见 [执行记录](android-kotlin-migration-status.zh-CN.md)。

## 获取依赖

```powershell
git clone https://github.com/ZARADEE/code_LINK.git
cd code_LINK
python scripts/setup-tools.py
./scripts/setup-remote.ps1
```

脚本从 Google 官方仓库下载 Android Build Tools 35.0.0、API 35 平台和 Platform Tools 37.0.1，从 Maven Central 下载 ZXing 3.5.3、Kotlin 2.0.21 编译器及其固定依赖、stdlib，以及仅用于 JVM 测试的 org.json 20240303。每份输入都校验固定 SHA-256，保存在被 Git 忽略的 `.tools`。Android SDK 的使用适用其[许可条款](https://developer.android.com/studio/terms)。QRCoder 1.6.0 由 NuGet 在 .NET 构建时还原。

仓库已经包含生成后的图标和动画。需要替换素材时，在 `assets/source/` 放入有权使用的 `naiwa_0066.jpg` 和 `naiwa_0050.gif`，安装 Pillow 后运行 `python scripts/prepare-assets.py`。

## 构建客户端

在仓库根目录的 PowerShell 中执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-desktop.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-android.ps1
```

输出分别为 `dist/desktop/CodeLink.exe`、`dist/desktop/clink.exe` 和 `dist/CodeLink-Android-zh-CN.apk`。桌面便携包必须保留整个输出目录。首次运行时，本机状态保存在该目录下的 `state`；不要把它打包或提交到仓库。

Android 使用固定 Kotlin 2.0.21，通过 -Xjdk-release=8 限定 JDK API 与 JVM target 为 8。构建顺序为 `aapt` 生成 R.java → Kotlin 编译器解析 Kotlin/Java 源码并输出 Kotlin class → `javac --release 8` 编译剩余 Java → `jar` → D8 → `zipalign` → `apksigner`。应用、JNI 探针和 JVM 测试共用 `scripts/android-jvm-tools.ps1`；每轮使用新的 class/DEX 目录并打包全部 `classes*.dex`。只有 stdlib 作为运行依赖进入 APK，编译器依赖留在构建机器。构建后自动验证 JNI、WebView 桥、运行类、资产、许可证、签名和 16 KB ZIP 对齐。构建脚本会生成本机调试签名文件 `.local/CodeLink.debug.keystore`。官方 2.0.0 APK 沿用原有开发签名；本地新生成的密钥和 CI 临时密钥不能覆盖官方安装包。覆盖升级须使用同一证书并保留已有安装；证书不一致时在独立测试设备上验证。密钥不随源码分发。

USB 安装需要已授权的 Android 设备：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-android.ps1 -Install
```

同一 USB 设备只使用一个 ADB 服务。本地安装和 `pad-ui.py` 优先查找已经运行的服务，避免探测未使用的端口时另起服务争用 USB。需要固定端口时设置 `$env:CODELINK_ADB_PORT='5037'`，真机脚本还应明确设置 `CODELINK_TEST_SERIAL`。

## 不依赖设备的检查

```powershell
python scripts/check-docs.py
node scripts/test-terminal-scroll.cjs
python scripts/localize-sources.py check
python -m unittest discover -s scripts -p test_localize_sources.py
./scripts/test-android-jvm.ps1
./scripts/build-remote-probe.ps1
dotnet run --project desktop/CodeLink.Smoke/CodeLink.Smoke.csproj --configuration Release -- --activity
```

CI 在 Windows runner 中执行桌面和 APK 构建、Kotlin/Java 混编及 JVM 行为测试、终端状态识别样例和文档检查。自动构建通过不能代替真机 USB、蓝牙、输入投递或厂商后台策略验收。

v1.4 新增 `python scripts/test-windows-package.py dist/desktop`，验证包内运行时、真实 WPF 窗口、CLI/代理通信和输入桥接；参数也可传入发布 ZIP，以验证用户下载并解压后的内容。打包读取本轮构建生成的 `build-files.json`，排除残留文件与本机状态。

该检查还会通过 `scripts/test-bluetooth-wizard.ps1` 操作隔离的配对窗口，验证蓝牙入口、二维码连接方式、离线提示、配对码刷新以及切回 USB。对 `dist/desktop-en` 运行相同命令可检查英文包。此项不需要蓝牙硬件；Android 权限、实际蓝牙传输与重连仍由真机验收覆盖。

`dotnet run --project desktop/CodeLink.Smoke/CodeLink.Smoke.csproj --configuration Release -- --pairing-checks` 验证配对确认仅在认证后出现，并检查旧版客户端重连兼容性。

Android 布局验收脚本为 `scripts/test-adaptive-layout.py`，需要 Pillow、已授权测试设备、运行中的测试代理，以及已构建的 `CodeLink.Smoke`。例如 `python scripts/test-adaptive-layout.py --serial YOUR_SERIAL --instance YOUR_TEST_INSTANCE`。脚本创建专用终端，临时调整窗口尺寸、旋转、字体与输入法，完成后恢复设置。手机窗口覆盖不能代替实体手机兼容性测试。Windows 向导可用 `scripts/test-connection-wizard.ps1 -DesktopPid YOUR_TEST_PID` 检查两次真实 USB 配对；两项设备测试均不在无设备 CI 上执行。

## 真机联调与实现

`scripts/test-pad-*.py`、`scripts/test-b-group-mark.py` 和 `scripts/resume-pad-background.py` 是维护者的验收脚本，包含测试机的端口、路径或界面坐标。使用前按自己的环境调整，连接测试平板，并新建专用终端，避免向工作中的命令行写入测试输入。

手机滑动与点击验收使用 `scripts/test-phone-terminal.py`，需要 Pillow、USB 调试和已完成远程配对的手机。设置 `CODELINK_TEST_SERIAL` 为 ADB 序列号、`CODELINK_TEST_DEVICE_ID` 为 Code Link 设备 ID；先在独立 Windows Terminal 窗口运行 `cmd /c python scripts/scroll-alt-fixture.py --click`，再执行该验收脚本。手机切到移动数据，电脑保留原网络；脚本移除业务端口的 ADB 反向映射，USB 只用于测试手势。结束后运行 `node scripts/scroll-acceptance.cjs cleanup-all`，并关闭测试终端。

同样设置设备变量后，运行 `python scripts/test-phone-ui.py` 验证横屏全屏、返回、输入框和电脑处理后的提醒清除。该脚本自动创建并清理专用终端，以模拟授权画面和恢复运行；不执行真实授权命令。测试手机从竖屏开始，保持已解锁和远程在线。

- [当前实现和兼容边界](implementation.zh-CN.md)
- [开发与验收记录](development-status.md)
- [初始技术方案](technical-proposal.zh-CN.md)，保留设计过程；实际行为以当前实现文档为准

## 网站

介绍页源文件在 `site`，GitHub Pages 工作流将 `docs/assets` 复制到站点的 `assets` 后发布。修改页面时同时检查标题、描述、canonical、社交分享图和 `sitemap.xml`。本地预览可将这两部分复制到 `.local/site-preview`，再运行 `python -m http.server --directory .local/site-preview 8080`。

中英文网页与抓取配置见[搜索与抓取说明](DISCOVERABILITY.md)。

## 发布包

构建两端后运行 `python scripts/package-release.py`，在 `dist/releases/v2.0.0` 生成 Windows ZIP、Android APK 与 `SHA256SUMS.txt`。脚本只打包应用文件，重新生成默认 `runtime.json`，排除本机配对、状态和调试文件。

`v*` 标签或手动运行 **Build release packages** 会生成 GitHub Actions 测试产物。CI 每次生成的 Android 调试密钥不同，产物不会自动覆盖公开 Release。维护者发布升级 APK 时应沿用发布密钥，并在 Release 中记录证书指纹和安装限制。

## Apple builds

Windows 与 Android 的构建脚本支持 `-Language zh-CN` 和 `-Language en`。英文 Windows 输出为 `dist/desktop-en`，英文 APK 为 `dist/CodeLink-Android-en.apk`。发布前构建两种语言，再运行打包脚本；发布文件会包含版本号和语言后缀。

翻译字典在 `localization/en.json`。新增文案后运行 `python scripts/localize-sources.py extract` 与 `check`，确保英文覆盖完整。生成目录 `.local/localized/en` 不应手动修改或提交。开发导读见 [源码导读](DEVELOPMENT.zh-CN.md)。

On a Mac with Xcode, .NET 10 SDK and XcodeGen, run `bash scripts/build-apple.sh`. This builds macOS arm64 / x64, iOS Simulator and an unsigned iOS device archive, then runs protocol, reminder and host integration checks. See [Apple setup and signing](APPLE.md).
