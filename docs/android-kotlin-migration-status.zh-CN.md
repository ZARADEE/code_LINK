# Android Kotlin 迁移执行记录

执行日期为 2026-12-16，基线提交为 `b0d74905c911a8f78cab922980608df99ab1e280`。按 [迁移计划](android-kotlin-migration-plan.zh-CN.md) 完成 15 个业务类的 Kotlin 源码迁移、自动检查及本地构建，并在 Android 16 ARM64 手机上通过覆盖升级、JNI、Remote、交互及后台恢复验收。其他设备和连接方式的待验证范围列在文末。

## 基线与范围

保留脚本构建、原生 View、WebView + xterm.js、现有同步模型与 Rust 传输核心。包名、版本、签名、协议和持久化格式保持兼容。Java 测试、aapt 生成的 R.java、探针 ProbeActivity.java 保留，持续验证混编；应用业务目录只有 15 个 `.kt` 实现，没有同名 Java 残留。

工作区原有迁移计划、Android 面试与 IPC 文档/PDF、窗口布局图片、两份导出脚本和 `tmpcid.pdf` 保留。相关面试文章仅更新当前语言、源码链接与构建事实，已有 PDF 没有重写。未发现适用的 AGENTS.md。验收完成后按用户授权提交并推送迁移代码与相关文档；无关的本地资料保留在工作区，未发布安装包。

## 工具链与工程整理

本机使用 JDK 21.0.7、Android Build Tools 35.0.0、平台 API 35，实际 D8 为 `8.6.2-dev`。Kotlin 固定为 2.0.21；[Android 官方兼容表](https://developer.android.com/build/kotlin-support) 对 Kotlin 2.0 要求 D8/R8 至少 8.5.10。编译器、依赖和 SHA-256 固定在 [工具准备脚本](../scripts/setup-tools.py)。

应用、探针和 JVM 测试共用 [编译入口](../scripts/android-jvm-tools.ps1)。aapt 生成 R.java，Kotlin 编译器解析 Kotlin/Java 引用并输出 Kotlin class，javac 编译剩余 Java，再由 D8 合并业务类、ZXing 和 stdlib。Kotlin 使用 `-Xjdk-release=8`，javac 使用 `--release 8`，同时限制 JDK API 和字节码目标；lambda 继续生成普通类。

每次构建使用独立的 class/JAR/DEX 目录，打包全部 `classes*.dex`，通过 UTF-8 response file 传参。JVM 测试实际使用含空格、中文的输出路径，双向调用及 R 引用通过。APK 仅增加 stdlib，编译器、reflect 实现和编译器使用的 coroutines 等依赖留在构建机器。测试使用真实 org.json 20240303，Android 继续使用平台 JSON 实现。

合并前 CI 在英文 Windows runner 暴露了启动器对中文 `@file` 路径和运行 classpath 的编码问题，应用中英 APK 构建均已通过，JVM 测试先后因参数文件名变成 `??` 和运行类无法加载而失败。现从参数文件所在目录传入 ASCII 相对文件名，文件内继续保存 UTF-8 的完整源码/输出路径；运行测试则使用 ASCII 路径的 classpath JAR，清单以 URI 编码引用原目录。保留含空格和中文的测试目录，并把 JVM 测试提前至 CI 原生构建前执行。

重复工具准备曾因运行中的 ADB 占用 `adb.exe` 失败。脚本现逐文件对照已校验 ZIP 的 SHA-256 内容，一致时跳过覆盖，不一致时重新提取；重跑准备通过，未停止 ADB。Windows NuGet 还原在沙箱中受限，获得工具联网批准后，中英构建均通过。

CI 和 release 工作流已加入统一 JVM 测试、本地化测试和探针构建；没有触发远程 GitHub Actions。旧 Java 行号补丁脚本 refine-android.py、repair-android-text.cjs 已退役，调用时明确报错退出。构建说明、源码导读和实际源码链接同步更新。

Kotlin stdlib 的 Apache-2.0 文本和 [上游 NOTICE](https://github.com/JetBrains/kotlin/blob/v2.0.21/license/NOTICE.txt) 已加入 `licenses/`，随应用和探针 APK 进入 `assets/licenses/`。用途见 [第三方声明](../THIRD_PARTY_NOTICES.md)。

## 分批结果与兼容性

| 阶段 | 已完成内容 | 证据目录 |
| --- | --- | --- |
| 工具链与基线 | 原 Java 源码、中英 APK、证书、Manifest、JVM 签名和测试；接入混编 | `baseline/` |
| 纯逻辑与辅助类 | OutputCache、ReminderState、WorkspaceStats、SessionCatalog、UiGlyph、FormDialog | `batch-2abc/`、`batch-2de/` |
| 连接与生命周期 | RemoteConnection、LinkConnection、LinkNotifications、LinkRuntime、LinkService | `batch-3connection/`、`batch-3runtime/` |
| 界面与语言边界 | MainActivity、ScanActivity、UiMessages、RemoteNative，英文生成器输出 Kotlin | `batch-3final/`、`final/` |

这些目录均位于 `.local/kotlin-migration/`。最终命令、退出码和耗时记录在 `final/results.json`，各命令输出为同目录 `.log`。

| 边界 | 本轮结果 |
| --- | --- |
| 应用身份 | 中英 APK 的二进制 Manifest、资源表及资源文件与对应 Java 基线逐字节一致；保留包名、版本、minSdk 28、targetSdk 34、组件与权限 |
| 签名 | apksigner 验证通过，证书 SHA-256 与基线一致 |
| 原生库 | APK 中 ARM64 库与基线逐字节一致，四个 JNI 导出保留；ELF LOAD 段至少 16 KiB 对齐，最终 APK 的 zipalign 检查通过 |
| JNI | RemoteNative 的 start/status/stop/networkChanged 均为 static native，描述符逐项匹配计划；保留 loadLibrary 初始化 |
| WebView | keys/scroll/pointer 的 public JVM 签名与 JavascriptInterface 注解检查通过；终端 HTML、脚本和 xterm 资产与基线逐字节一致 |
| 界面常量 | MainActivity 五个颜色常量与旧 class 一致；旧 JVM 字符串对照确认关键协议字段、JS 与 UI 测试标识保留 |
| 持久化 | 保留 SharedPreferences 文件名、键、CodeLinkDevice alias 和 AES-GCM 格式；原 Java 导出的三个 Properties 样本经 Kotlin 恢复、更新与确认提醒测试通过 |
| 线程与协议 | 保留实例锁、发送锁、volatile、generation 隔离、主线程分发、心跳退避，以及大端四字节长度、UTF-8、1 MiB 限制；Rust 源码未改 |
| 提醒与目录 | 原三个 Java 测试断言未改；新增旧批次/请求恢复、去重、重试、缓存阈值、缺失状态及目录身份测试 |
| 本地化 | 471 条文案检查通过；模板、嵌套表达式、原始字符串、转义、C#/XML 兼容与重复生成通过；英文目录旧 UiMessages.java 已清除 |

证书 SHA-256 为 `8f8dc24abf0f576ef3767289d59e224cf4f3884cbf90f83579702dbbcfd7c7f7`，供本轮基线与产物对照；其他机器新生成的调试密钥不具有相同身份。

[JVM 接口检查](../scripts/check-android-jvm-api.py) 和 [APK 检查](../scripts/check-android-apk.py) 已接入应用和探针构建，持续验证签名、运行类、资产和许可。探针保留 Java 消费者，验证对 Kotlin 静态 native 入口的编译调用；本轮另用同签名仪器程序实际调用已安装应用中的四个 native 入口，结果通过。

### 明确的行为调整

使用普通类保留模型的对象身份与集合顺序，按初始化时机区分非空、lateinit 和可空字段。SharedPreferences 平台可空返回值为非空字段提供既有默认值或空串回退，有效存量数据的格式与含义保持一致。

扫码页额外修复一个生命周期问题：跨线程读取的 busy/finished 使用 volatile，并在识别结果发布前和主线程回调执行前检查 Activity 是否已销毁，防止退出后再提交结果。相机接口、预览数据复制与 250 ms 节流保留。未引入 Compose、协程、Gradle 或新的网络框架。

## 最终检查与产物

以下入口均在本轮通过，退出码为 0。

```powershell
python scripts/setup-tools.py
python scripts/check-docs.py
python scripts/localize-sources.py check
python -m unittest discover -s scripts -p test_localize_sources.py
node scripts/test-terminal-scroll.cjs
./scripts/test-android-jvm.ps1
./scripts/build-android.ps1 -Language zh-CN
./scripts/build-android.ps1 -Language en
./scripts/build-remote-probe.ps1
git diff --check
```

本地化有 8 个测试；JVM 入口运行原三个 Java 测试，以及 MigrationCompatibilityTest、SessionCatalogTest、JvmInteropTest、UiMessagesTest，并分别验证中英文 UiMessages。已知服务消息按语言映射，终端文本、美元符号、转义与 Unicode 用户内容原样保留。Android 完整构建包含 Rust 构建，没有使用 SkipNativeBuild，最终 Kotlin 编译无警告。

| 语言 | Java 基线 APK | Kotlin APK | 增量 | 完整构建耗时 |
| --- | ---: | ---: | ---: | ---: |
| zh-CN | 7,963,743 B | 8,684,790 B | 721,047 B，9.05% | 52.86 s |
| en | 7,967,839 B | 8,688,886 B | 721,047 B，9.05% | 39.69 s |

两种语言均为单 DEX，包含 1,450 个类，基线为 447 个。新增类主要来自完整 stdlib 和 Kotlin 生成代码，沿用 D8，不增加 R8 压缩步骤。详细 ZIP、摘要和原生库证据在 `final/artifacts.json`、`final/elf-segments.log`。表格使用真机验收前完整复建的耗时；构建缓存与 Cargo 锁等待会影响结果，这些时间仅作执行记录，不能推导性能变化。启动与连接尚未进行可重复的性能测量。

| 产物 | SHA-256 |
| --- | --- |
| `dist/CodeLink-Android-zh-CN.apk` | `62524a31ab18d3a865a62d746516a0a2a7250e52c80e3685e7712b660c3b0f14` |
| `dist/CodeLink-Android-en.apk` | `b9be42b925bac01850ad8752fd1ce00ab74cb956cd3528a0040475dbbdd97dd8` |

探针输出保持 `.local/remote-probe/android/probe.apk`。Windows 中英构建均通过，使用独立输出 `.local/kotlin-migration/desktop-zh-CN` 和 `desktop-en`，用于共享本地化及本地打包验证。通过 `CODELINK_BUILD_OUTPUT_ZH_CN`、`CODELINK_BUILD_OUTPUT_EN` 指定这两个目录后，`python scripts/package-release.py` 已生成 `dist/releases/v2.1.0` 下的两个 Windows ZIP、两个 Android APK 与 SHA256SUMS.txt，退出码为 0。四份产物均通过校验和及 ZIP CRC 核对，Windows ZIP 的语言、默认 runtime.json、许可证及本机状态排除检查通过。构建与打包日志见 `final/package-results.json` 及同目录日志，未发布这些产物。

## 真机验收与待验证项

设备为 PGFM10，Android 16 / API 36，arm64-v8a。本轮连接的是用户已授权手机；原应用保持安装，使用同证书 `adb install -r` 从 Java 版覆盖为最新中文 Kotlin APK。安装耗时 2.91 s，安装后从手机读取的 APK SHA-256 与上述中文产物相同。

| 项目 | 本轮实际结果 | 本地证据 |
| --- | --- | --- |
| 覆盖升级 | 覆盖前后 `connection` 的 12 个键、`terminal-presentation` 的 4 个键逐值相同，Keystore alias 仍存在；验证时没有导出配对明文 | `device/upgrade.json`、`snapshot.json`、`compare.json` |
| 启动与 JNI | 应用正常启动；四个 native 方法实际调用成功；有效配置 ready、无效配置拒绝、重复 stop 安全、networkChanged 可调用 | `device/native.json` |
| 公网 Remote | 通过隔离 Windows 代理配对，实际走 `relay`，测试端口无 ADB reverse；ADB 离线期间代理仍报告手机 Remote 在线 | `device/remote-report.json`、`background.json` |
| 真实终端输入 | 应用实际发送按钮投递唯一标记，Windows ConPTY 中的读取程序收到同一标记，发送后输入框清空 | `device/instrument-ui.json`、`received.txt` |
| 界面与生命周期 | 13 项检查通过，覆盖横竖屏、全屏与输入切换、草稿、WebView 脚本执行、Home 往返、Activity 重建及后台保持连接 | `device/instrument-ui.json`、`instrument-ui.log` |
| B 组与熄屏 | 两个真实任务中首个完成不提前产生批次未读；最后一个在熄屏时完成后产生未读和系统通知；前台服务进程保持一致 | `device/background.json` |
| 进程恢复 | 强制停止后重新启动，原 B 组未读及批次身份保留，已保存凭据自动重连 Remote | `device/background.json` |
| 恢复与清理 | 原配对和展示配置逐值恢复，私有快照删除；测试辅助 APK、测试终端及隔离代理清理；最新 Kotlin APK 留在手机 | `device/restore.json`、`cleanup.json`、`final-restored.png` |

以上文件位于 `.local/kotlin-migration/`，仅记录本轮结果。凭据快照在手机应用私有目录内保存、恢复后删除；原应用未卸载、未清数据。恢复后手机显示原来的已保存 USB 配对，原电脑端口当时未提供服务，因此该旧连接显示离线；测试 Remote 配置已撤销。

### ADB 断连定位与修复

本轮观察到 5037 与 5038 两个 ADB 服务轮流持有同一 USB 设备。原辅助脚本用 ADB 本身探测备用端口，会启动第二个服务，导致 USB 被争用。已将本轮测试固定为 5037，并停止备用服务；修改 `scripts/pad-ui.py` 与 `scripts/build-android.ps1 -Install`，先用 TCP 检查已有服务，再查询设备，无运行服务才启动默认端口。可通过 `CODELINK_ADB_PORT` 明确指定端口。修复后单服务设备查询、应用内交互、后台验收、恢复和截图均通过。

持续刷新的终端页面还会使 `uiautomator` 等待空闲超时。后续交互改用同签名应用内仪器程序，直接操作真实 View，发送结果由真实终端独立核对。没有把辅助工具超时记为应用崩溃。

| 范围 | 剩余验收 |
| --- | --- |
| 连接与认证 | LAN、蓝牙完整往返；错误证书/邀请/code 拒绝；真实断网与 Wi-Fi/蜂窝切换后的恢复。native 网络变更调用已验证，物理网络切换未验证 |
| 界面与交互 | 实体平板、系统键盘细节、终端触摸滚动/点击、图标表单和扫码退出 |
| 后台提醒 | A 组逐项、部分已读、桌面解决后的清除及更长时间的厂商后台策略 |
| 平台与测量 | API 28 设备及可重复的启动、连接和长期后台指标 |

源码迁移、自动检查与本机 Android 16 的上述真机验收已完成；完整发布验收继续使用此矩阵补足其余环境。
