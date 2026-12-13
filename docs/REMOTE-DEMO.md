# 手机远程演示与复现

本文归档 2.0 的跨网操作录像。当前 2.1 界面见[新版展示](UI-SHOWCASE.md)。

[观看历史视频](https://zaradee.github.io/code_LINK/assets/remote-demo.mp4) · [MP4 文件](assets/remote-demo.mp4) · [验收摘要](../research/remote-demo-acceptance.json)

## 本次实际完成的操作

2026-12-05，Windows 与 Android 均运行 Code Link 2.0.0 中文正式包。Android 真机型号 PGFM10，关闭 Wi-Fi、开启移动数据，状态栏显示 5G。手机应用使用 `Remote`，主机报告路径为 `relay`。

手机在两个独立的托管终端中各发送一次 `run`，演示包装脚本随后在 Windows 执行真实仓库检查。

| 步骤 | 实际结果 |
| --- | --- |
| 终端手势检查 | `node scripts/test-terminal-scroll.cjs` 输出 PASS，退出码 0 |
| 查看汇总组 | 第一项结束，界面显示本轮完成 1 / 2 |
| 文档检查 | `python scripts/check-docs.py` 检查当时的 28 份 Markdown、资源链接和站点元数据，退出码 0 |
| 查看汇总组 | 两项均为“本轮完成”，出现“本轮全部完成”提醒 |
| 横屏查看 | 展示同一手势检查终端的实际输出与进程退出码 0 |

![同一电脑和手机的实际完成画面](assets/remote-demo-overview.png)

## 怎样复现

1. 安装 Windows 与 Android 正式包。源码目录也可以双击根目录的 [Start-CodeLink.cmd](../Start-CodeLink.cmd) 启动桌面端。
2. 电脑开启远程连接，手机扫描远程邀请，确认手机显示“远程 已连接”。[配对步骤](REMOTE.md)
3. 在仓库根目录打开两个独立的 PowerShell 终端。需要托管终端时，可使用应用包里的 `clink.exe terminal --cwd <仓库路径> --name <任务名> --new-window`，并映射给手机。
4. 手机关闭 Wi-Fi，使用移动数据。在第一个终端输入 `node scripts/test-terminal-scroll.cjs`，在另一个输入 `python scripts/check-docs.py`。电脑需要已安装 Node.js 和 Python。先运行 `echo hello` 可以检查最小输入输出链路。
5. 在 Android 将这两个终端放到 B 汇总组，其他工作窗口移入 A 组。B 组只统计本轮实际运行过的任务；观察单个完成和整批完成的区别。
6. 若想严格保留本次“输入 run 后才启动”的节奏，可用一个等待标准输入的脚本包住检查命令。录像中的包装脚本执行完检查后等待 4 秒，方便查看结果；这段停留不代表任务耗时。

不同终端的状态识别可能不同。外部窗口需要可识别的任务状态；本次使用托管进程的实际退出状态。失败、中断、未知和断线不能算成功。

## 素材说明

- MP4 来自连续 Android 截屏，原始采样约每秒 1.5 帧，按时间戳以 1.5 倍速播放，约 32 秒。动图只展示关键画面。
- USB 连接用于截屏和模拟点按。应用输入与输出使用 iroh Remote；桌面端可能自动重建备用 ADB reverse 映射，不能据此声称录制期间没有 USB 映射。
- Windows 窗口截图在任务结束后另行采集，与 Android 完成画面排版，不是双端同步屏幕录像。
- 公开素材模糊了电脑名、本机路径、无关窗口和无关提醒。终端输出、退出码、完成计数和提醒状态保留实际画面。
- 本次验证应用内的批量完成提醒。此前失败录制未用于本次展示；本次也未演示系统通知横幅或 Codex 授权。

## English summary

The physical Android phone used cellular data with Wi-Fi off. The app reported `Remote`, and the Windows host reported a relay path. Input from Android triggered two real repository checks on Windows. Both processes exited 0; the phone showed 1 / 2 first, then the batch completion reminder.

The video is encoded from continuous device screenshots, sampled at about 1.5 fps and played at 1.5x. USB was used for capture and simulated taps. The Windows still was captured separately after completion. Privacy masks do not replace results or status. This recording demonstrates the in-app batch reminder.
