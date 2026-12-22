# MinisPro（OpenMinis 非官方衍生版 / Unofficial Fork of OpenMinis）

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Upstream: OpenMinis](https://img.shields.io/badge/Upstream-OpenMinis%20v1.16-informational.svg)](https://github.com/OpenMinis/OpenMinis)
[![Platform: Android](https://img.shields.io/badge/Platform-Android%208.0%2B%20(arm64)-brightgreen.svg)](https://github.com/xiaofanliu525-ctrl/MinisPro/releases)

> **重要声明 / Important Disclaimer**
>
> - **中文**：**MinisPro** 是基于 **[OpenMinis](https://github.com/OpenMinis/OpenMinis)**（基线提交 `91901db`，v1.16）二次开发的**非官方衍生分支**，继续遵循 **[GPL-3.0](LICENSE)** 协议开源，与 OpenMinis 官方及原作者**无隶属或背书关系**。应用内置的可选 **Root 工具箱** 与 **完全权限（Full-Auto）** 档位允许 Agent 在无确认的情况下执行高权限命令，误操作或模型幻觉可能导致**数据丢失、应用损坏或设备异常**，请自行承担风险（软件按原样提供，不附带任何担保）。请**勿**将 MinisPro 的 Bug 或崩溃日志发往 `OpenMinis/OpenMinis`，请提交至 **[MinisPro Issues](https://github.com/xiaofanliu525-ctrl/MinisPro/issues)**。完整的 GPLv3 修改声明、署名及隐私说明见 **[MINISPRO_NOTICE.md](MINISPRO_NOTICE.md)**。
> - **English**: **MinisPro** is an **unofficial derivative fork** of **[OpenMinis](https://github.com/OpenMinis/OpenMinis)** (base commit `91901db`, v1.16), licensed under **[GPL-3.0](LICENSE)** and **not affiliated with or endorsed by** the OpenMinis authors. Optional **Root Toolbox** and **Full-Auto (`完全权限`)** modes allow the agent to execute privileged commands without confirmation prompts; misuse or faulty model outputs can cause **data loss, broken apps, or device bricking**. Distributed **AS IS, WITHOUT ANY WARRANTY**. Please **do not** send MinisPro bug reports or crash logs to `OpenMinis/OpenMinis` — use **[MinisPro Issues](https://github.com/xiaofanliu525-ctrl/MinisPro/issues)** instead. See **[MINISPRO_NOTICE.md](MINISPRO_NOTICE.md)** for full GPLv3 modification notices, attribution, and privacy summary.

**中文** | MinisPro 采用独立包名 `com.minispro.app`（可与原版 `com.openminis.app` 并存），在保留完整本机 Alpine Linux 沙箱、多模型接入、浏览器自动化与原版核心能力的基础上，新增 Pro 工作台、3D 球面记忆星图、思考透视、斜杠命令启动器、Root 工具箱与分层权限策略引擎。

**English** | MinisPro uses an independent package ID (`com.minispro.app`, installs side-by-side with `com.openminis.app`). Built on OpenMinis's on-device Alpine Linux sandbox, multi-provider runtime, and browser automation, it adds a Pro workbench, 3D Spherical Memory Star Graph, Thinking X-Ray, Slash Command Launcher, Root Toolbox, and a 4-tier policy engine.

---

## 核心新增能力 / Key Additions (`v2.4.0-pro.1`)

| 模块 / Module | 中文说明 | English Description |
|---|---|---|
| **3D 记忆星图 / 3D Memory Star Graph** (`MemoryHubScreen`) | 基于双时态 SQLite + FTS4 记忆库（`BiTemporalMemoryCore` / `MemoryV2Store`）的斐波那契球面力导向图，支持 `0.32×`–`10.0×` 缩放、单指旋转与惯性滑动，默认关闭自动旋转，文本布局缓存流畅渲染。 | Interactive Fibonacci-sphere 3D knowledge graph over bi-temporal SQLite + FTS4 memory (`BiTemporalMemoryCore` / `MemoryV2Store`) with `0.32×`–`10.0×` zoom, 1-finger orbit + flick inertia, no ambient auto-rotation, and cached label rendering. |
| **思考透视 / Thinking X-Ray** (`BrainXRayScreen`) | 可视化时间轴回放 Agent 的结构化推理轨迹（`ThinkingTrace`、`ThinkingTraceStore`）。 | Visual timeline and replay of structured agent reasoning traces (`ThinkingTrace`, `ThinkingTraceStore`). |
| **斜杠命令启动器 / Slash Command Launcher** (`SlashCommandPickerSheet`) | 支持直接键入 `/` 或通过分类卡片搜索点击触发斜杠命令。 | Categorized, searchable slash command picker combining typed `/` commands with one-tap cards. |
| **Pro 工作台与动效 / Workbench & Motion Shell** (`ProWorkbenchShell`, `ProControlCenterScreen`, `MinisMotion`) | 统一工作台外壳、顶部状态栏、快捷工具抽屉与智能启动台。 | Unified Pro workbench shell, top status bar, quick utility sheets, and smart launchpad. |
| **4 档权限策略 / 4-Tier Policy Engine** (`PolicyEngine`) | 支持从严格审批到 **完全权限（Full-Auto）** 的分层控制档位。 | Configurable permission tiers up to **Full-Auto (`完全权限`)** alongside safer interactive modes. |
| **Root 工具箱与审计 / Root Toolbox & Audit Log** (`RootShellManager`, `RootToolbox`, `RootAuditLog`) | 面向已 Root 设备的可选高权限工具、虚拟显示辅助与持久化审计日志。 | Optional root-assisted device control, virtual display helpers, and persistent audit logging for rooted devices. |
| **编辑、防卡死与回滚 / Editing, Guard & Undo** (`minispro-core`) | `ShadowGitManager`（后悔药快照）、`ApplyPatchEngine`、`HashlineEditEngine`、`StuckDetectorV2`、`ModelProfileAdapter`（DeepSeek 友好预设）及 `ExperienceDistiller`。 | `ShadowGitManager` (undo checkpoints), `ApplyPatchEngine`, `HashlineEditEngine`, `StuckDetectorV2`, `ModelProfileAdapter` (DeepSeek-friendly defaults), and `ExperienceDistiller`. |
| **上游隔离 / Upstream Separation** | 独立包名 `com.minispro.app`，更新检查仅指向 `xiaofanliu525-ctrl/MinisPro`，崩溃分享走系统通用分享面板，关于页展示完整 GPLv3 署名与链接。 | Dedicated package ID (`com.minispro.app`), fork-scoped update checking (`xiaofanliu525-ctrl/MinisPro`), generic crash-share chooser, and GPLv3 attribution inside Settings → About. |

### 暂缓与规划 / Deferred & Roadmap

- **SkyDive（实时悬浮操控 / real-time overlay control）**
  - 中文：实现代码保留在仓库中（`SkyDiveCore`、`SkyDiveRuntime`、`SkyDiveOverlayHud`）以便继续研究，目前通过 `FeatureFlags.SKYDIVE_ENABLED = false` 默认禁用。
  - English: Source files are kept in-tree (`SkyDiveCore`, `SkyDiveRuntime`, `SkyDiveOverlayHud`) for continued research and disabled by default via `FeatureFlags.SKYDIVE_ENABLED = false`.
- **DSH 插件兼容 / DSH Plugin Compatibility**
  - 中文：已记录为后续设计方向，当前尚未实现（`PluginKernel` 仅包含最小骨架）。
  - English: Noted for future design exploration; not yet implemented (`PluginKernel` currently holds a minimal skeleton).

---

## 下载安装 / Download (Android APK)

- 中文：预编译 Debug APK（含 SHA-256 校验值）与对应源码标签发布在 **[Releases 页面](https://github.com/xiaofanliu525-ctrl/MinisPro/releases)**。
- English: Prebuilt debug APKs (with SHA-256 checksums) and matching source tags are published on the **[Releases page](https://github.com/xiaofanliu525-ctrl/MinisPro/releases)**.
- 包名 / Package ID: `com.minispro.app`
- 架构与系统 / ABI & SDK: `arm64-v8a`（`minSdk 26`, `compileSdk 36`, `targetSdk 35`）

---

## 从源码构建 / Building from Source

中文：MinisPro 沿用 OpenMinis 的原生沙箱架构（PRoot、rclone/Tailscale、Alpine minirootfs），原生二进制需从源码构建而未提交进仓库。完整首次构建指南请参考 **[BUILDING.md](BUILDING.md)**。

English: MinisPro ships the same native sandbox architecture as OpenMinis (PRoot, rclone/Tailscale, Alpine minirootfs), so native binaries are built from source rather than committed to git. See **[BUILDING.md](BUILDING.md)** for the complete upstream build guide.

### Android (Linux / macOS)

```sh
git clone --recurse-submodules https://github.com/xiaofanliu525-ctrl/MinisPro.git
cd MinisPro

# Requires NDK r28+, Go 1.25+, gomobile, JDK 21, and Android SDK 36
./deps/build_proot.sh && ./scripts/prepare_android_sandbox.sh
./deps/build_rclone_android.sh
mkdir -p src/android/app/libs && cp deps/build/rclone/rclone.aar src/android/app/libs/

cd src/android
./gradlew :minispro-core:test :app:assembleGithubDebug
```

### Android (Windows PowerShell 说明 / Notes)

1. 使用 **JDK 21**（`$env:JAVA_HOME = "<path-to-jdk21>"`）。更高版本 JDK（如 JDK 25）可能导致 Kotlin 的 Java 版本解析失败。/ Use **JDK 21**; newer JDKs (e.g. JDK 25) can break Kotlin's Java version parser.
2. 设置 `$env:ANDROID_HOME` 与 `$env:ANDROID_SDK_ROOT` 指向 Android SDK（需包含 `platforms;android-36`、`build-tools;36.0.0`、`ndk;28.2.13676358`、`cmake;3.22.1`）。/ Point `$env:ANDROID_HOME` and `$env:ANDROID_SDK_ROOT` at Android SDK 36 + NDK 28.2.13676358 + CMake 3.22.1.
3. 将 **Git Bash**（`C:\Program Files\Git\bin`）加入 `PATH`，供 `stageDebugSkillAssets` 调用 `bash`。/ Ensure **Git Bash** is on `PATH` for `stageDebugSkillAssets`.
4. 保持 `src/android/app/src/main/assets/default_mount/` 下脚本为 **LF 换行**（仓库已通过 `.gitattributes` 锁定）。/ Keep **LF line endings** on sandbox mount assets (enforced via `.gitattributes`).
5. 本仓库仅附带 Unix `gradlew`，Windows 下请使用 Gradle `9.8.2` 的 `gradle.bat`（或 Android Studio）执行 `:minispro-core:test :app:assembleGithubDebug`。/ Run `:minispro-core:test :app:assembleGithubDebug` via Gradle `9.8.2` `gradle.bat` or Android Studio.

---

## 仓库目录 / Repository Layout

```text
src/android/minispro-core/   Pure-Kotlin MinisPro core (memory, thinking, policy, slash, edit, undo)
src/android/app/             Android app (Kotlin / Compose) + JNI native code + Pro UI & Root toolbox
src/ios/                     Upstream OpenMinis iOS app (unchanged base)
src/shared/                  Assets shared by both platforms
deps/                        Native dependency build scripts and vendored sources
docs/specs/                  Architecture and interface specifications
scripts/                     Rootfs preparation and developer tooling
```

---

## 致谢与上游项目 / Upstream Credit: OpenMinis

中文：全部基础移动端 Agent 架构——本机 Alpine Linux 沙箱、浏览器自动化、多服务商运行时、技能系统、定时任务、备份同步以及 iOS/Android 工程基础——均源自 **[OpenMinis](https://github.com/OpenMinis/OpenMinis)**（官网：[openminis.app](https://openminis.app)）。

English: All foundational mobile agent architecture — the on-device Alpine Linux sandbox, browser automation, multi-provider runtime, skills system, scheduled tasks, backup sync, and iOS/Android engineering — originates from **[OpenMinis](https://github.com/OpenMinis/OpenMinis)** (official site: [openminis.app](https://openminis.app)).

- **→ [OpenMinis/OpenMinis](https://github.com/OpenMinis/OpenMinis)** — 上游仓库 / upstream repository (GPLv3, read-only mirror; see [CONTRIBUTING.md](CONTRIBUTING.md))
- **→ [OpenMinis/MinisSkills](https://github.com/OpenMinis/MinisSkills)** — 社区技能库 / community skills repository
- **→ [OpenMinis/AwesomeMinis](https://github.com/OpenMinis/AwesomeMinis)** — 社区用例集合 / curated workflows and use cases

### 第三方开源致谢 / Third-Party Acknowledgements

完整版本与许可证清单见 **[THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)**：

- **Sandbox**: [iSH](https://github.com/ish-app/ish) / [ish-arm64](https://github.com/OpenMinis/ish-arm64) (GPLv3), [PRoot](https://github.com/termux/proot) / [OpenMinis/proot](https://github.com/OpenMinis/proot) (GPLv2), Termux `libproot-loader*.so` (GPLv2), [talloc](https://talloc.samba.org) (LGPLv3+), [Alpine Linux](https://alpinelinux.org).
- **Backup & Networking**: [rclone](https://github.com/rclone/rclone) (MIT/MPL-2.0/LGPL-3.0), [Tailscale](https://github.com/tailscale/tailscale) (BSD-3-Clause).
- **Media & Text**: [FFmpeg](https://ffmpeg.org) (LGPL-2.1+), [LAME](https://lame.sourceforge.io) (LGPL), [cppjieba](https://github.com/yanyiwu/cppjieba) (MIT), [KaTeX](https://katex.org) (MIT).
- **Android**: [AndroidX & Jetpack Compose](https://developer.android.com/jetpack), [OkHttp](https://square.github.io/okhttp/), [Coil](https://coil-kt.github.io/coil/), [kotlinx](https://github.com/Kotlin), [multiplatform-markdown-renderer](https://github.com/mikepenz/multiplatform-markdown-renderer), [Reorderable](https://github.com/Calvin-LL/Reorderable), [ACRA](https://github.com/ACRA/acra) (Apache-2.0), [Shizuku](https://github.com/RikkaApps/Shizuku-API) (MIT).

---

## 许可证 / License

中文：MinisPro 遵循与 OpenMinis 相同的 **[GNU General Public License v3.0](LICENSE)**（GPL-3.0）许可协议。捆绑的第三方许可证列于 **[THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)**，下游修改声明见 **[MINISPRO_NOTICE.md](MINISPRO_NOTICE.md)**。

English: MinisPro is licensed under the **[GNU General Public License v3.0](LICENSE)** (GPL-3.0), the same license as OpenMinis. Bundled third-party licenses are listed in **[THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)**, and downstream changes are documented in **[MINISPRO_NOTICE.md](MINISPRO_NOTICE.md)**.

## 问题反馈 / Issues

- **MinisPro Issues**: <https://github.com/xiaofanliu525-ctrl/MinisPro/issues>
- **Upstream OpenMinis**: <https://github.com/OpenMinis/OpenMinis>（请勿向上游提 PR 或 MinisPro 专属 Bug / please do not open PRs or MinisPro-specific bug reports upstream）
