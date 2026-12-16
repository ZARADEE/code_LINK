# Android Java → Kotlin 调整计划书

编制日期：2026-12-14。适用项目：Code Link 当前仓库。执行者：具备本仓库读写、构建和测试能力的 coding agent。

当前状态（2026-12-16）：15 个业务类的源码迁移与自动检查已完成；Android 16 ARM64 手机已完成最新 APK 覆盖安装，并通过 JNI、Remote、终端输入、草稿与生命周期、B 组熄屏提醒及进程恢复测试。逐批执行、兼容性证据及其他环境的待验证项见 [执行记录](android-kotlin-migration-status.zh-CN.md)。下文的基础盘点和基线命令保留迁移前状态，未勾选项仍需对应环境验收。

## 执行目标与约束

将 `android/app/src/main` 中现有 15 个手写 Java 业务类逐批迁移到 Kotlin，保持当前功能、协议、数据和 Android 应用身份兼容。全过程分成三大步，每步达到验收条件后再进入下一步。

默认技术路线是沿用 PowerShell 脚本构建，接入固定版本的 Kotlin/JVM 命令行编译器。Gradle、Compose、协程、Flow、Room、KMP 和网络框架替换另立任务；本次保留原生 View、WebView + xterm.js、线程池、Handler 和 Rust 传输核心。Kotlin 迁移不预设性能提升，性能与包体变化使用实测记录。

### 已核实的项目基础

| 项目 | 当前实现与迁移影响 |
| --- | --- |
| Android 构建 | `scripts/build-android.ps1` 调用 aapt → javac → jar → D8 → zipalign → apksigner；没有 Gradle 构建文件 |
| 编译与系统版本 | CI 使用 JDK 21；Java 输出目标为 8；SDK 平台为 35；Manifest 的 minSdk 为 28、targetSdk 为 34 |
| Android 架构 | 当前 APK 打包 `arm64-v8a/libcodelink_remote.so`，保留 16 KB 对齐设置 |
| Java 数量 | 应用业务源码 15 个；`android/tests` 下 3 个测试；另有 `native/remote/probe/android/ProbeActivity.java` |
| 连接 | `LinkConnection` 管理 USB/LAN TLS、蓝牙、配对认证、消息收发及重连；`RemoteConnection` 管理 native 句柄和网络回调 |
| 生命周期 | `LinkService` 持有前台服务和 WakeLock；`LinkRuntime` 持有进程级连接、提醒和输出缓存，状态更新切回主线程 |
| 界面 | `MainActivity` 集中处理手工 View 布局、WebView、JavaScript 桥、横屏全屏、草稿和授权交互；源码有大量同一行内的逻辑，行数不足以衡量复杂度 |
| JNI | Rust 导出 `Java_com_codelink_app_RemoteNative_*`，依赖准确的 JVM 类名、静态方法名及描述符 |
| 本地化 | `scripts/localize-sources.py` 扫描 `.java` 等源码，生成英文源码副本，并额外生成英文 `UiMessages.java` |
| 单元测试 | 3 个测试通过 `main()` 和显式断言运行；CI 直接使用 javac/java，没有 JUnit |
| 其他平台 | Windows 为 C#，Apple 为 Swift，远程核心为 Rust；共享脚本的调整需维持这些平台的原有行为 |

执行前重新核对以上状态。后续仓库发生变化时，以当前源码为准，将差异写入执行记录再调整任务细节。

### 必须保持的兼容性

1. 应用包名 `com.codelink.app`，Manifest 中 Activity/Service 名称、Intent action、extra 名称、权限、主题和组件启动方式。
2. 当前 minSdk/targetSdk、ARM64 范围、原生库名称和签名证书。保留当前版本号；正式发布时再按发布任务安排递增版本。
3. `connection`、`terminal-presentation` SharedPreferences 文件名及现有键；`CodeLinkDevice` Keystore alias；AES-GCM 存储格式、设备 ID、配对凭据及远程身份。
4. `ReminderState.save()/restore()` 的 Properties 键、批次、请求去重和已读恢复语义。Properties 输出含时间注释，比较恢复后的行为及键值，不要求原始文本逐字节相同。
5. 现有 JSON 字段、枚举字符串、四字节长度前缀的网络字节序、1 MiB 消息限制、邀请协议和证书指纹校验。
6. 主线程状态更新、发送锁、连接 generation 隔离、心跳与重连间隔、资源归属和幂等关闭语义。暂时保留现有同步模型。
7. WebView 注入对象名、`@JavascriptInterface` 方法名和参数、JavaScript 调用契约、UI 的 `contentDescription` 测试标识。
8. 通知 channel ID、通知 ID、PendingIntent 标识和 `CodeLinkRuntime=` dump 格式，供已有通知与验收脚本继续使用。

### Agent 工作规则

- 本文件供执行任务引用；当前用户若只要求编写或评审计划，完成文档后结束，业务迁移在用户要求执行时开始。
- 执行迁移时先读取适用的 `AGENTS.md`、检查 `git status --short`，记录基线提交与已有未提交文件，保留用户改动。
- 默认逐批执行。每批只做一种可审查的变更，转换后改善可读性和空值表达；架构调整与功能修复分开记录。
- 接入编译器、调整本地化、迁移各批业务、JNI 和最后清理分别形成可独立审查的变更。按当前会话授权决定是否提交、开 PR；不默认发布或推送。
- 一般实施选择由 agent 自行完成。遇到依赖访问、签名密钥、测试设备等实际约束，先完成不受影响的工作，再说明缺少什么；遵守当前执行环境的审批规则。
- 构建缓存只在本轮专用 `.local` 子目录内清理。删除前验证绝对路径在仓库预期子目录中；保留密钥、原生库、用户数据和历史基线 APK。不得使用 `git clean`、强制 reset 或批量删除 `.local`。
- 不读取或输出私有密钥及凭据内容，不卸载正在使用的客户端。签名不匹配时使用独立测试设备，保留覆盖升级验收为待完成项。
- 真机脚本只能作用于明确选择的测试设备和专用测试终端；先审查脚本中的默认设备、实例、路径和坐标，再运行。

## 第一步：接通 Kotlin 工具链，建立可复现基线

目标：业务保持 Java 实现时，已经能稳定构建 Java/Kotlin 混合 APK、英文包、远程探针和 JVM 测试。

### 1.1 记录迁移前基线

- 阅读 `docs/BUILDING.md`、`scripts/build-android.ps1`、`scripts/build-remote-probe.ps1`、`scripts/setup-tools.py`、`scripts/localize-sources.py`、`.github/workflows/ci.yml`、`.github/workflows/release.yml`。
- 盘点 15 个应用 Java 类、3 个测试和 ProbeActivity 的依赖，记录 Java 调用所需构造函数、字段、静态方法及检查型异常契约。
- 执行本节基线命令，记录工具版本、退出码和原有失败。缺少依赖时按 `docs/BUILDING.md` 准备环境。
- 构建迁移前中英文 APK，保存到本轮 `.local/kotlin-migration/baseline`；记录 SHA-256、证书指纹、包大小、Manifest 和 DEX 列表。已有原生库可先用 `-SkipNativeBuild` 迭代，但最终须跑完整构建。
- 从旧实现导出脱敏的 Properties 提醒样本，覆盖部分已读 B 组、待处理请求、下一批次和异常状态。记录当前 JNI 的 `javap -s -p` 输出。

基线检查命令，逐条执行并核对退出码：

```powershell
git status --short
python scripts/check-docs.py
python scripts/localize-sources.py check
node scripts/test-terminal-scroll.cjs
New-Item -ItemType Directory -Force .local/kotlin-migration/baseline-tests
javac -encoding UTF-8 -d .local/kotlin-migration/baseline-tests android/app/src/main/java/com/codelink/app/ReminderState.java android/app/src/main/java/com/codelink/app/OutputCache.java android/app/src/main/java/com/codelink/app/WorkspaceStats.java android/tests/ReminderStateTest.java android/tests/OutputCacheTest.java android/tests/WorkspaceStatsTest.java
java -cp .local/kotlin-migration/baseline-tests com.codelink.app.ReminderStateTest
java -cp .local/kotlin-migration/baseline-tests com.codelink.app.OutputCacheTest
java -cp .local/kotlin-migration/baseline-tests com.codelink.app.WorkspaceStatsTest
./scripts/build-android.ps1 -Language zh-CN
./scripts/build-android.ps1 -Language en
./scripts/build-remote-probe.ps1
```

### 1.2 接入固定版本编译器与混编

涉及文件：`scripts/setup-tools.py`、`scripts/build-android.ps1`；建议新增 `scripts/android-jvm-tools.ps1` 和 `scripts/test-android-jvm.ps1`，抽取应用、探针和测试共用的编译逻辑。

实施要求：

1. 查询官方兼容表，检测当前 `d8.bat --version` 的实际版本，选择与现有 D8 兼容的稳定 Kotlin 编译器；固定下载地址和 SHA-256，并记录选择依据。不要使用浮动 latest。若必须更新 D8/Build Tools，作为本步中的独立兼容变更验证。
2. Kotlin 编译器落在 `.tools`，和现有下载工具一样校验摘要并安全解压。JVM 输出目标先与现有 Java 8 对齐。
3. Kotlin 文件统一放在现有 `android/app/src/main/java/com/codelink/app` 下，使用 `.kt` 扩展名，减少本地化复制路径变动。英文生成目录保持现有结构。
4. aapt 先生成 `R.java`。随后让 kotlinc 解析 Kotlin 与相关 Java 源码引用，输出 Kotlin class；javac 再使用 Kotlin class、stdlib、Android SDK 和 ZXing 编译剩余 Java 与 R.java。kotlinc 能解析 Java 源码不等于替代 javac，必须验证双向引用和 R 引用。
5. 明确 stdlib 及实际运行依赖的来源，送入 D8 作为程序输入；不得仅添加到编译 classpath。避免重复类，不打包编译器本体或无用的 reflect。
6. 检查现有 D8 desugaring 配置能处理本轮生成字节码；不依赖高于 minSdk 的 JVM API。必要时调整编译选项并以低版本设备验证。
7. 打包全部 `classes*.dex`。现脚本只添加 `classes.dex`，接入 stdlib 后须处理可能出现的附加 DEX，使用干净 DEX 目录避免旧文件混入。
8. 每次构建清理或新建本轮专属 class/JAR/DEX 目录，防止 `.java` 改成 `.kt` 后残留 class 掩盖缺失编译或造成重复类。
9. 保持 `-Language`、`-Install`、`-SkipNativeBuild` 行为、APK 路径、原生库、签名和对齐设置。自动验收优先单独指定设备安装，避免 `-Install` 的 `-d` 在多设备环境选错目标。
10. 添加最小 Kotlin 启动调用验证以及 Java↔Kotlin 双向引用编译样例。样例放测试区域，验证完清除临时业务占位调用。

### 1.3 先改本地化和测试入口

- `localize-sources.py` 增加 `.kt` 扫描，并验证 Kotlin 普通字符串、转义、多行字符串以及 `$name`、`${expression}` 模板的识别和表达式保留。不要只增加后缀就宣布完成。
- 本轮迁移文案默认沿用原字符串拼接，减少翻译字典键变化；涉及模板时以测试确认解析与翻译契约。
- 为 Kotlin 源码生成实现专门的字符串转义，包括美元符号、反斜杠、引号、换行及 Unicode；不要直接把 Python JSON 字符串当作 Kotlin 源码字面量。
- 第一阶段 `UiMessages` 保持 Java，生成器仍输出对应 Java。第三阶段转换它时，生成器同步改为只输出 Kotlin，显式清除生成目录中旧版同名 Java，避免重复 JVM 类。
- 为词法边界与本地化生成添加聚焦测试，例如新增 `scripts/test_localize_sources.py`，可通过 `python -m unittest discover -s scripts -p test_localize_sources.py` 运行；确认原有 C#、XAML/XML 处理没有回归。
- `test-android-jvm.ps1` 支持 Java/Kotlin 被测源码混编及现有 Java 测试运行，失败返回非零；保留三个测试类的执行语义与断言。
- `ci.yml` 用统一 JVM 测试入口替换硬编码 javac 命令，加入本地化测试和探针构建检查；`release.yml` 通过相同工具准备与构建入口获得 Kotlin 支持。为 CI 设定合理超时，保留既有平台检查。
- 探针使用共用编译逻辑；第一步 `RemoteNative.java` 和 `ProbeActivity.java` 均保持原样，为后续 JNI 转换做好混编准备。

### 第一步完成条件

- [x] 固定版本工具可在空的本轮输出目录中构建成功，Java↔Kotlin 双向调用及 R 引用通过。
- [x] 中英文 APK、探针 APK、3 个现有 JVM 行为测试和本地化测试通过。
- [x] APK 确认包含 stdlib 所需运行类、全部 DEX、原生库和现有资产；签名指纹、应用身份和系统版本要求保持一致。
- [x] 在测试设备启动含 Kotlin 调用的 APK，无缺类、字节码验证或 JNI 加载错误；设备不可用时记录此项待验证。
- [x] 原有文档与终端 JavaScript 测试通过；记录实际工具版本、命令和失败归因。

## 第二步：逐类迁移纯逻辑与界面辅助类

目标：利用已有行为测试控制语义变化，保持 Java 主链路正常调用 Kotlin 类。

### 2.1 按依赖顺序迁移

每完成一批，运行统一 JVM 测试、本地化检查以及中英文 APK 构建，再继续下一批。

| 批次 | 文件顺序 | 实施与验收重点 |
| --- | --- | --- |
| 2A | `OutputCache.java` → `.kt` | 保留 reset 替换、切换会话清空旧输出、后台增量追加；文本超过 120000 字符时截取末尾 100000 字符 |
| 2B | `ReminderState.java` → `.kt` | 保留嵌套 Item/Notice 类、LinkedHashMap/LinkedHashSet 顺序、状态判断优先级、请求去重、批次与持久化语义 |
| 2C | `WorkspaceStats.java` → `.kt` | 保留真实总数与 B 组本轮完成提醒的区别；现有 Java 测试继续验证 `from()` 与字段访问 |
| 2D | `SessionCatalog.java` → `.kt` | 保留 JSONObject/JSONArray 行为、映射窗口身份、未映射目录项与会话合并规则；仍按当前字段处理缺失值 |
| 2E | `UiGlyph.java`、`FormDialog.java` → `.kt` | 保留 Canvas 绘制、颜色数值、表单校验、提交 JSON、HTTPS 限制与回调行为；用真机或模拟器检查相关界面 |

### 2.2 混编规则与行为对照

- 在剩余 Java 调用方尚未迁移时，按需使用 `@JvmStatic`、`@JvmField`、`const val` 和 `@Throws` 保留原有调用形式。Kotlin 属性默认生成 getter/setter，不能假设仍是 public 字段。
- 检查 Java 调用方的受检异常 catch；Kotlin 默认不会生成相同的 throws 声明。用编译结果和 `javap` 确认契约。
- 逐个判断 `String?`、`JSONObject?` 和 Android 平台类型。保留“缺失”“空字符串”“JSON null”的区别；避免批量添加 `!!`。
- 不顺手把所有模型改成 data class。只有明确需要值语义时再改，避免 equals/hashCode、对象身份和集合行为变化。
- 保留纯 JVM 类对 Android 与 org.json 的依赖边界。SessionCatalog 的新增测试若需要 org.json，显式加入测试运行依赖，不把 Android stub 当成可运行实现。
- 原有 3 个 Java 测试暂时保留，直接验证迁移后的 Kotlin 生产类；最终允许测试仍使用 Java，应用业务源码迁移完成不依赖测试扩展名。
- 加入旧 Java 保存样本 → Kotlin 恢复 → 更新/确认提醒的行为对照。若要保留降级兼容，再验证 Kotlin 保存样本可被基线 Java 读取。
- 针对现有测试未覆盖的边界补充聚焦用例，例如缓存阈值两侧、空会话、缺失状态、重复请求和失败后重试；已有断言完整保留。

### 第二步完成条件

- [x] 以上 6 个生产类已经迁移为 Kotlin，没有同名 Java/Kotlin 实现并存。
- [x] 原 3 个 Java 测试不删减断言且全部通过；旧状态样本恢复和必要新增边界用例通过。
- [x] 中英文 APK、探针构建、文档检查、终端 JavaScript 测试和本地化测试通过。
- [ ] 剩余 Java 类能继续调用 Kotlin 类；图标、表单和会话列表在可用测试环境完成检查。
- [x] 属性可空性、公共 API、序列化和行为差异已记录，没有待解释的语义变化。

## 第三步：迁移连接、生命周期与 UI，完成兼容验收

目标：完成其余 9 个生产类的 Kotlin 迁移，覆盖真实连接、后台、升级和界面交互，并清理旧脚本假设。

### 3.1 连接、通知和运行时分批转换

建议顺序及约束：

1. **`RemoteConnection`**：保留 native handle 的创建与释放、网络回调注册/反注册、网络切换处理、句柄访问同步、超时和幂等 close。闭包引用初始化中的属性时明确初始化顺序。
2. **`LinkConnection`**：保留所有 volatile 字段、`synchronized(this)` 和发送专用 lock 的语义。Kotlin 中 `@Volatile` 与 `synchronized` 使用相同共享对象；不把原来的锁替换成不相关的 companion/object 锁。
3. **`LinkNotifications`**：保留 channel ID、权限检查、通知点击路由、去重与取消规则。桌面已处理授权后，对应系统通知和红点应一并清除。
4. **`LinkRuntime`**：保留 Application Context 单例、主线程分发、Activity 订阅/退订、后台输出缓存和签名去重。Activity 重建不得另起连接；保留同步 dump 的超时和字段。
5. **`LinkService`**：保留启动前台时机、`connectedDevice` 类型、START_STICKY、STOP action、WakeLock 的获取/释放和服务销毁处理。系统重建传入的 Intent 可能为 null。

LinkConnection 专项检查：

- 邀请验证、SHA-256 证书指纹、设备授权、远程 code 与本地 code 的区别不变。
- DataInputStream/DataOutputStream 的长度前缀与 UTF-8 编码不变；Byte 转 hex 时保留无符号掩码。
- Socket、输出流和网络回调只由对应 generation 使用；旧连接的 finally 不能清掉新连接。
- 断线不自动重发未确认输入；心跳 watchdog、退避及 jitter 边界不变。
- 维持异常分类、资源释放和错误文案。后续引入协程时再单独设计取消传播。

### 3.2 转换主界面与扫码

将 `MainActivity`、`ScanActivity` 转为 Kotlin。MainActivity 可先做 Java 内的局部方法整理，再按功能块转换；各批次保持可构建。

重点验收：

- `onCreate`、`onNewIntent`、`onSaveInstanceState`、`onConfigurationChanged`、`onDestroy` 及源码中其他订阅/退订回调。
- 单栏/双栏切换、终端选择、输入草稿、全屏进入与返回、软键盘、WebView 重建及销毁。
- JavaScript 桥的 JVM 可见性、`@JavascriptInterface`、原有注入对象和 keys/scroll/pointer 参数；继续在要求的线程执行。
- 同步电脑/本地查看、回到最新、pointer 请求、scrollEpoch 和待响应滚动的失效处理。
- Activity 销毁后的回调、Handler 消息和线程池清理，不泄漏已销毁 Activity 或重复发命令。
- 颜色常量从 Java int 迁移时处理 Kotlin 整数字面量范围，避免颜色值变化；Kotlin `inner` 与嵌套类按是否引用外部实例明确选择。
- ScanActivity 的相机释放、预览 byte[] 复制、扫码节流及退出后的回调。CameraX 替换另立任务。

### 3.3 完成 UiMessages 与 JNI 入口

这一批处理最终边界，完成应用全部 15 个类的迁移。

**UiMessages**：中文源码改为 `UiMessages.kt`；英文生成器输出同一 JVM 类对应的 Kotlin 实现，保持 `server(String)` 调用约定。清理英文目录中旧生成的 Java 文件，并验证多次 generate、语言来回切换和干净构建都没有重复类。

**RemoteNative**：在其余链路稳定后转换。先在测试产物验证 Kotlin 声明生成准确的 JVM 方法，再替换生产入口。不得根据 companion/object 源码形式推断 JNI 一定兼容。

目标 JVM 类仍是 `com.codelink.app.RemoteNative`，四个方法均保持 static native：

| 方法 | JVM 描述符 | Rust 导出符号 |
| --- | --- | --- |
| start | `(Ljava/lang/String;)J` | `Java_com_codelink_app_RemoteNative_start` |
| status | `(J)Ljava/lang/String;` | `Java_com_codelink_app_RemoteNative_status` |
| stop | `(J)V` | `Java_com_codelink_app_RemoteNative_stop` |
| networkChanged | `(J)V` | `Java_com_codelink_app_RemoteNative_networkChanged` |

- 使用 `javap -s -p` 检查产物中 native 所在的准确类名、static/native 标记及描述符；保留 `System.loadLibrary("codelink_remote")` 初始化行为。
- 保留 Rust 当前实现，使用探针确认库可加载且四个 native 方法都能被实际解析、调用；具体启动与停止使用隔离配置。
- `build-remote-probe.ps1` 编译 Kotlin RemoteNative、Java ProbeActivity 并打包所需运行依赖；保留 ProbeActivity 为 Java，用作混编消费者。
- 若无法保持上述 JNI 契约，暂停该类替换，定位编译声明问题；在完成前继续以现有 Java 入口保持可用，明确记录此类尚未迁移。

### 3.4 清理脚本、工作流和文档

- 全仓搜索旧 Java 路径、javac 硬编码列表和 `.java` 后缀假设，覆盖 `scripts`、`.github/workflows`、`docs` 与 README。
- `scripts/refine-android.py` 会改写 LinkConnection/MainActivity，`scripts/repair-android-text.cjs` 会改写 MainActivity。先审查引用；对已无用途的历史脚本增加明确退役说明和失败退出，或在确认无调用后移除，避免重新生成旧 Java 实现。
- 更新 `docs/BUILDING.md`、`docs/DEVELOPMENT.zh-CN.md` 及实际引用这些路径的实现文档；给出统一 JVM 测试入口和编译器准备方法。
- 更新第三方声明中 Kotlin stdlib 的许可说明，按选定版本的实际许可证核对随包要求。
- 保持 `scripts/package-release.py` 的既有输入/输出约定，验证两种语言打包和校验和生成；仅生成本地产物。
- 本计划的历史 Java 文件名用于说明来源，可以保留；活动构建入口和源码链接必须指向实际存在的实现。

### 3.5 验收矩阵

| 范围 | 必测场景 | 可复用入口或证据 |
| --- | --- | --- |
| JVM 逻辑 | 提醒、输出缓存、工作台统计、旧状态恢复 | `scripts/test-android-jvm.ps1`，保留原 3 个测试 |
| 本地化 | 中英文生成、模板/转义、跨语言服务消息、终端内容不被翻译 | `localize-sources.py check/generate` 与新增单元测试 |
| 构建 | 干净输出目录、中英 APK、探针、全部 DEX、同签名 | `build-android.ps1`、`build-remote-probe.ps1`、apksigner/ZIP 清单 |
| JNI | 加载、start/status/networkChanged/stop、重复关闭、网络切换 | `scripts/run-remote-probe.py`；先阅读其前提及参数 |
| 连接 | USB、LAN、蓝牙、远程；重连、断网、Wi-Fi/移动数据切换 | 专用测试终端、实际设备日志及相关既有脚本 |
| 安全 | 错证书拒绝、过期邀请、错误 code、已有授权重连 | 审查后使用 `scripts/test-remote-security.py`；该脚本主要验证主机，Android 校验路径另做真机验证 |
| 终端 | 输出、输入、同步滚动、本地查看、点击、授权/问题处理 | `node scripts/test-terminal-scroll.cjs`、`scripts/test-phone-terminal.py` |
| 布局 | 手机/平板、横竖屏、全屏返回、草稿、键盘、Activity 重建 | `scripts/test-phone-ui.py`、`scripts/test-adaptive-layout.py` |
| 后台提醒 | A 组逐个、B 组汇总、部分已读、桌面解决后清除、熄屏恢复 | `scripts/test-pad-reminders.py`、`scripts/test-pad-background.py`，运行前核实硬编码环境 |
| 覆盖升级 | 同证书旧 APK → Kotlin APK，配对、分组、名称、已读、远程身份保留 | 独立设备或维护者授权的升级测试，不用卸载代替 |
| 平台兼容 | Android 9/API 28 和近期系统；中英界面；实际 ARM64 环境 | 可用真机/模拟器清单，写明设备与 API；模拟器不替代蓝牙/后台真机验收 |
| 打包与文档 | 两种语言、发布文件命名、许可证、源码链接 | `scripts/package-release.py`、`python scripts/check-docs.py` |

设备测试的现有命令形式如下，先按 `docs/BUILDING.md` 创建隔离测试环境，再逐条执行。尖括号内容是待填值，不能原样运行。

```powershell
$env:CODELINK_TEST_SERIAL = '<测试设备序列号>'
$env:CODELINK_TEST_DEVICE_ID = '<Code Link 测试设备 ID>'
python scripts/test-phone-ui.py
python scripts/test-phone-terminal.py
python scripts/test-adaptive-layout.py --serial '<测试设备序列号>' --instance '<测试代理实例>' --language zh-CN
python scripts/test-adaptive-layout.py --serial '<测试设备序列号>' --instance '<测试代理实例>' --language en
```

phone-terminal 前置条件包括专用 `scroll-alt-fixture.py --click` 测试窗口；手机使用远程配对并选择该窗口。现有研究结果只作历史参考，不得把旧的 `research/*.json` 当作本次通过证据。

### 第三步完成条件

- [x] 应用目录下 15 个原手写业务类均为 Kotlin；无同名 Java 残留；允许保留 aapt 生成的 R.java、Java 测试和 ProbeActivity。
- [x] JVM 测试、本地化检查与测试、文档检查、终端 JavaScript 测试及中英 APK/探针完整构建全部通过。
- [x] JNI 的 JVM 签名核对与应用内仪器实际调用通过，Rust 协议和实现保持兼容（独立 Java 探针另已编译通过）。
- [x] 验收矩阵逐项有本次结果；缺少硬件或发布证书的项目明确为“待验证”，不得将整体标记为发布就绪。
- [x] 覆盖升级验证保存数据、应用身份、通知与授权状态；没有用卸载重装规避升级问题。
- [ ] 记录 APK 大小、构建耗时和可重复测量的启动/连接指标；出现缺类、ANR、重复连接、输入重发或状态丢失时先修复。
- [x] 旧脚本假设、文档、许可和 CI 均已更新；本地修改不包含用户凭据、缓存或无关变更。

2026-12-16 执行说明：真机启动、应用 JNI 实际调用、同证书覆盖升级和 Remote 主路径已验收。未勾选复合项仍包含图标表单及设备性能测量；API 28、实体平板、LAN/蓝牙、真实网络切换和其余提醒场景待补，细项见执行记录。

### 本步最终命令与结果报告

以下命令在第一步约定的新入口实现后运行，逐条核对退出码：

```powershell
python scripts/check-docs.py
python scripts/localize-sources.py check
python -m unittest discover -s scripts -p test_localize_sources.py
node scripts/test-terminal-scroll.cjs
./scripts/test-android-jvm.ps1
./scripts/build-android.ps1 -Language zh-CN
./scripts/build-android.ps1 -Language en
./scripts/build-remote-probe.ps1
git diff --check
git status --short
```

完成报告应分别给出“源码迁移”“自动检查”“真机验收”“发布条件”的状态。无测试设备时继续完成代码和自动检查，整体标记为“源码迁移完成，真机验收待完成”；不把构建成功写成全部功能已经验收。

### 执行记录与故障处理

执行时新建 `docs/android-kotlin-migration-status.zh-CN.md`，维护以下记录，详细日志放 `.local/kotlin-migration/`；可提交证据须先脱敏。

| 字段 | 记录内容 |
| --- | --- |
| 基线 | 提交 SHA、工作区已有改动、工具版本、设备/系统和证书指纹 |
| 当前进度 | 第几步、第几批、已迁移文件、下个可执行任务 |
| 本批变更 | 代码、脚本、API 与行为是否有差异 |
| 验证 | 命令、退出码、日期、产物及证据位置 |
| 待验证项 | 设备、证书或外部前提；影响哪一条验收条件 |
| 故障 | 现象、最小复现、定位、修复或恢复到哪一批 |

每批失败时先定位当前批次，不扩大改动范围。用独立提交的 revert 或精确恢复本轮差异回退，保留用户改动。Android 安装降级还受版本号和签名限制；源码回退不等于设备可直接覆盖安装旧 APK，设备恢复策略需单独核实，保留数据验证为前提。

后续 agent 接手时，先阅读本计划、进度记录和 `git diff`，从首个未完成任务继续；对已通过的检查只在相关变更影响结果时复验。

### 给执行 Agent 的启动指令

```text
请执行 docs/android-kotlin-migration-plan.zh-CN.md 中的 Android Java → Kotlin 迁移计划。
先核查当前仓库状态与已有用户改动，创建或更新进度记录，再按三大步顺序实施。
沿用脚本构建和现有 Android 架构；每批通过对应检查后继续。
重点保持 JNI、配对与提醒持久化、网络协议、线程同步、后台生命周期和中英构建兼容。
自行完成可逆的实现与检查；设备或证书缺失时继续其余工作，并准确列出待验证项。
输出实际改动、命令结果、兼容性证据与剩余任务，遵守本次会话对提交、推送和发布的授权范围。
```

### 官方技术依据

- [Kotlin 命令行编译器](https://kotlinlang.org/docs/command-line.html)：支持独立编译器接入现有脚本构建。
- [Kotlin 对应的 D8/R8 兼容要求](https://developer.android.com/build/kotlin-support)：独立调用 D8 时同样需要核对编译器兼容性。
- [Java 调用 Kotlin](https://kotlinlang.org/docs/java-to-kotlin-interop.html)：核对字段、静态方法、类名和异常声明的 JVM 契约。
- [Android 为现有应用添加 Kotlin](https://developer.android.com/kotlin/add-kotlin)：逐步引入和代码转换的官方说明。

执行时核验所选版本的官方资料。工具版本、下载地址和摘要以实际验证后的固定配置为准。
