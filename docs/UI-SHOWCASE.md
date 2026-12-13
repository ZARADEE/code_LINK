# Code Link 2.1 界面展示 / UI showcase

2026-12-13，Windows 桌面客户端、OPPO Find X6（PGFM10）与 Lenovo TB371FC 的实际运行截图。界面语言为中文。

中英文 README 沿用大图、GIF 与网站视频入口。主展示对应当前 2.1 界面，2.0 跨网连续录像保留在[历史演示](REMOTE-DEMO.md)。

## 高清截图

| 界面 | 素材 | 展示内容 |
| --- | --- | --- |
| 桌面与手机首页 | [组合大图](assets/ui-2.1-overview.png) | 绘画、GIF、Real-Time Alerts 与最近连接入口 |
| Windows 首页 | [原尺寸截图](assets/ui-2.1-desktop-home.png) | 普通窗口与空设备状态 |
| Windows 工作台 | [原尺寸截图](assets/ui-2.1-desktop-workspace.png) | 导航、终端列表、输出区及已配对设备；私人终端正文模糊，仅展示布局 |
| 手机首页 | [原尺寸截图](assets/ui-2.1-phone-home.png) | 一屏首页、已连接电脑与工作台入口 |
| 手机工作台 | [原尺寸截图](assets/ui-2.1-phone-workspace.png) | 实际终端列表、状态统计与底部导航 |
| 手机终端 | [原尺寸截图](assets/ui-2.1-phone-terminal.png) | 终端正文、快捷键与输入区 |
| Pad 横屏工作台 | [原尺寸截图](assets/ui-2.1-pad-workspace.png) | 双栏布局与实际 PadLandscapeRoundtrip 回显 |
| 连接面板 | [面板截图](assets/ui-2.1-connect.png) | 远程、USB、蓝牙、局域网与邀请粘贴入口 |
| 状态变化 | [前后对照](assets/ui-2.1-reminders.png) | 待处理 1→0，B 组完成 0/4→1/4；应用内状态 |
| 动态速览 | [GIF](assets/ui-2.1-tour.gif) · [MP4](assets/ui-2.1-tour.mp4) · [静态封面](assets/ui-2.1-poster.png) | 五组真实截图，各停留 4.5 秒，总长 22.5 秒 |

## 采集与处理

截图分别采集后排版，动图和视频是截图编排，并非连续操作录像。未将静态设计稿作为运行截图，也未改写连接状态、统计数字或测试输出。裁去截图中的系统状态栏、桌面边缘和导航栏；移除手机顶部开发者刷新率浮层。Pad 刷新率浮层覆盖了应用标题，因此保留原样。

私人电脑名、本机路径和无关会话标题已模糊。Windows 工作台的私人终端正文整块模糊；手机和平板保留测试终端的实际输出。原始截图仅保存在本机。

## 验证范围

Pad 已完成双栏、键盘、草稿恢复、终端切换及实际输入回传检查；网络修正后，远程主动导入邀请、保存配对重连与 relay 数据通道通过检查。详情见 [2.1 界面验收](../design/ui-review/README.md)。

手机截图来自 2.1 迭代期间的 USB、输入及状态变化检查。最终 2.1 APK 已覆盖安装，安装后设备断开，未据此宣称最终手机全流程通过。本次更新没有重新录制跨网连续操作。

## English

These are actual Chinese 2.1 client captures from December 13, 2026, arranged for the existing README overview / GIF / website video format. The 22.5-second tour consists of five still compositions, not a continuous interaction recording. The table links to full-resolution images.

Private host names, paths and unrelated session titles are blurred. Desktop workspace output is also blurred and shows layout only. Phone and tablet test output and status counters remain as captured. System chrome was cropped; the phone refresh-rate overlay was removed. The Pad refresh-rate overlay overlaps the app title and remains visible.

Pad layout, keyboard, drafts, terminal switching, input round trips and Remote relay checks are recorded in the [2.1 acceptance report](../design/ui-review/README.md). Phone captures document partial checks during the 2.1 iteration; they do not establish final end-to-end acceptance after the last APK installation. The earlier continuous cellular-data demonstration remains in the [2.0 archive](REMOTE-DEMO.md).
