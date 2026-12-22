# MinisPro 声明、署名与修改记录 / Notice, Attribution & Modification Log

**中文** | MinisPro 是基于 **[OpenMinis](https://github.com/OpenMinis/OpenMinis)**（上游基线提交 `91901db`，v1.16）衍生开发的**非官方下游分支**，遵循 **GNU General Public License v3.0**（[LICENSE](LICENSE)）开源许可。MinisPro 与 OpenMinis 官方及原作者**无隶属、背书或官方维护关系**。请**勿**将 MinisPro 的问题或崩溃日志提交给 `OpenMinis/OpenMinis` 或原作者，请统一提交至 **[MinisPro Issues](https://github.com/xiaofanliu525-ctrl/MinisPro/issues)**。

**English** | MinisPro is an **unofficial downstream fork** of **[OpenMinis](https://github.com/OpenMinis/OpenMinis)** (base upstream commit `91901db`, v1.16), licensed under the **GNU General Public License v3.0** ([LICENSE](LICENSE)). MinisPro is **not affiliated with, endorsed by, or maintained by** the OpenMinis authors. Please **do not** report MinisPro issues or send MinisPro crash logs to `OpenMinis/OpenMinis` or upstream maintainers — use **[MinisPro Issues](https://github.com/xiaofanliu525-ctrl/MinisPro/issues)** instead.

---

## GPLv3 合规声明 / GPLv3 Compliance Statement

- **§5a 修改声明 / Modification Notice**
  - 中文：本衍生作品基于 `OpenMinis/OpenMinis`（`91901db`）修改，最后整理发布日期为 **2026-12-23**，维护者为 `xiaofanliu525-ctrl`（署名 `Linmo`）。主要改动见下方摘要，完整变更记录保存在 Git 提交历史中。
  - English: This derivative work was modified from `OpenMinis/OpenMinis` (`91901db`) on **2026-12-23** by the MinisPro maintainer (`xiaofanliu525-ctrl` / `Linmo`). Key modifications are summarized below and recorded in full in git history.
- **§5b 许可证保留 / License Preservation**
  - 中文：整个组合作品（含新增的 `src/android/minispro-core` 模块）继续采用 **GPL-3.0** 协议发布。所有原始版权声明、[LICENSE](LICENSE) 与 [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)（包括 PRoot GPL-2.0、Termux `libproot-loader*.so` GPL-2.0、Samba `talloc` LGPL-3.0、rclone、Tailscale、FFmpeg、LAME、cppjieba 等）均完整保留。
  - English: The entire combined work — including the new `src/android/minispro-core` module — is licensed under **GPL-3.0**. All original copyright notices, [LICENSE](LICENSE), and [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md) (including PRoot GPL-2.0, Termux `libproot-loader*.so` GPL-2.0, Samba `talloc` LGPL-3.0, rclone, Tailscale, FFmpeg, LAME, cppjieba, etc.) remain intact.
- **§5d 界面法律声明 / Appropriate Legal Notices in UI**
  - 中文：Android 应用内 **设置 → 关于 / Settings → About** 页面同时提供 MinisPro 仓库、上游 OpenMinis (GPLv3)、GPL-3.0 许可证与本修改声明的链接，并展示中英文双语无担保声明。
  - English: The Android **Settings → About** screen displays links to the MinisPro repository, upstream OpenMinis (GPLv3), GPL-3.0 license, and this notice, along with a bilingual warranty disclaimer.
- **§6 对应源代码 / Corresponding Source**
  - 中文：每个已发布 APK 对应的完整源代码与构建脚本均公开托管在 <https://github.com/xiaofanliu525-ctrl/MinisPro>。
  - English: Complete source code and build scripts corresponding to every published APK release are hosted at <https://github.com/xiaofanliu525-ctrl/MinisPro>.
- **无担保声明 / No Warranty**
  - 中文：本软件**“按原样”提供，不附带任何明示或默示担保**（包括但不限于适销性及特定用途适用性担保）。
  - English: MinisPro is distributed **"AS IS", WITHOUT ANY WARRANTY**, without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.

---

## 下游身份信息 / Downstream Identity

| 项目 / Field | 值 / Value |
|---|---|
| 应用名称 / App Name | `MinisPro` |
| Android 包名 / Application ID | `com.minispro.app`（可与原版 `com.openminis.app` 并存 / installs side-by-side with `com.openminis.app`） |
| 版本 / Version | `2.4.0-pro.1` (`versionCode = 104`) |
| 更新源 / Update Feed | `BuildConfig.RELEASE_REPO` 与 `UpdateChecker.RELEASES_URL` 仅指向 `xiaofanliu525-ctrl/MinisPro`（不会覆盖原版 / never targets `OpenMinis/OpenMinis`） |
| 崩溃报告与反馈 / Crash & Feedback | 已移除原版 `dev@openminis.app`、上游 Telegram 群及上游 GitHub Issues 入口，避免下游问题打扰原作者 / Removed upstream mailbox, Telegram group, and Issues links from in-app feedback & crash flows |
| OpenRouter 请求头 / Attribution Headers | `HTTP-Referer` 与 `X-Title` 均标识为 `MinisPro` (`https://github.com/xiaofanliu525-ctrl/MinisPro`) |

---

## 相对 OpenMinis (`91901db`, v1.16) 的修改摘要 / Summary of Modifications

日期 / Date: **2026-12-23**

1. **新增纯 Kotlin 核心模块 `minispro-core`** (`src/android/minispro-core/`)
   - 中文：双时态记忆核心（`BiTemporalMemoryCore`）、基于 SQLite + FTS4 的存储（`MemoryV2Store`）与历史回填（`MinisProHistoryBackfill`）；结构化思考轨迹（`ThinkingTrace`、`ThinkingTraceStore`）；分类斜杠命令目录（`SlashCommandCatalog`）；含 `完全权限` 在内的 4 档策略引擎（`PolicyEngine`）；Shadow-Git 回滚检查点（`ShadowGitManager`）；补丁与哈希行编辑引擎（`ApplyPatchEngine`、`HashlineEditEngine`）；防卡死检测（`StuckDetectorV2`）；DeepSeek 友好模型适配（`ModelProfileAdapter`）；插件内核骨架（`PluginKernel`）；工作区核心（`WorkspaceCore`）；以及功能开关（`FeatureFlags`）。
   - English: Bi-temporal memory core (`BiTemporalMemoryCore`), FTS4 SQLite store (`MemoryV2Store`), and history backfill (`MinisProHistoryBackfill`); structured thinking traces (`ThinkingTrace`, `ThinkingTraceStore`); categorized slash command catalog (`SlashCommandCatalog`); 4-tier policy engine (`PolicyEngine`) including Full-Auto (`完全权限`); shadow-git undo checkpoints (`ShadowGitManager`); patch & hashline edit engines (`ApplyPatchEngine`, `HashlineEditEngine`); stuck-loop guard (`StuckDetectorV2`); DeepSeek-friendly adapter (`ModelProfileAdapter`); plugin kernel skeleton (`PluginKernel`); workspace core (`WorkspaceCore`); and feature flags (`FeatureFlags`).
2. **Android 界面与工作台重构 / UI & Workbench Overhaul**
   - 中文：新增 Pro 工作台外壳（`ProWorkbenchShell`、`ProControlCenterScreen`、`ProTopStatusBar`、`ProUtilitySheets`、`ChatSmartLaunchpad`、`SlashCommandPickerSheet`、`MinisMotion`）；**3D 球面记忆星图**（`MemoryHubScreen`，斐波那契球面力导向、`0.32×`–`10.0×` 缩放、单指旋转与惯性、无自动旋转、文本布局缓存）；**思考透视**（`BrainXRayScreen`）；**Root 工具箱与原生 chroot 运行时**（`RootShellManager`、`RootToolbox`、`RootAuditLog`、`RootVirtualDisplay`、`NativeChrootRuntime`）及经验蒸馏（`ExperienceDistiller`、`AppShortcutCache`）。
   - English: New Pro workbench shell (`ProWorkbenchShell`, `ProControlCenterScreen`, `ProTopStatusBar`, `ProUtilitySheets`, `ChatSmartLaunchpad`, `SlashCommandPickerSheet`, `MinisMotion`); **3D Spherical Memory Star Graph** (`MemoryHubScreen`, Fibonacci-sphere force layout, `0.32×`–`10.0×` zoom, 1-finger orbit + flick inertia, no ambient auto-rotation, cached text layouts); **Thinking X-Ray** (`BrainXRayScreen`); **Root Toolbox & Native Chroot Runtime** (`RootShellManager`, `RootToolbox`, `RootAuditLog`, `RootVirtualDisplay`, `NativeChrootRuntime`); and experience distillation (`ExperienceDistiller`, `AppShortcutCache`).
3. **功能开关 / Feature Flag — SkyDive**
   - 中文：保留 `SkyDiveCore` / `SkyDiveRuntime` / `SkyDiveOverlayHud` 实现代码以供后续研究，当前通过 `FeatureFlags.SKYDIVE_ENABLED = false` 默认禁用。
   - English: `SkyDiveCore` / `SkyDiveRuntime` / `SkyDiveOverlayHud` source files are retained for future research and disabled by default via `FeatureFlags.SKYDIVE_ENABLED = false`.
4. **Windows 构建兼容性 / Windows Build Compatibility**
   - 中文：将 `src/android/app/src/main/assets/default_mount/` 下 18 个沙箱脚本统一为 LF 换行并新增 `.gitattributes` 锁定；扩展 `deps/build_proot.sh` 支持 `ANDROID_HOME` / `ANDROID_SDK_ROOT` 及 `windows-x86_64` NDK 主机标签（不含任何本机硬编码路径）。
   - English: Normalized 18 sandbox scripts under `src/android/app/src/main/assets/default_mount/` to LF line endings with `.gitattributes`; extended `deps/build_proot.sh` to check `ANDROID_HOME` / `ANDROID_SDK_ROOT` and `windows-x86_64` NDK host tags (no hardcoded local paths).
5. **隐私与上游隔离 / Privacy & Upstream Separation**
   - 中文：移除个人实体硬编码默认项，更新检查/Issues/关于页全部指向 `xiaofanliu525-ctrl/MinisPro`，并停止向原作者邮箱发送下游崩溃日志。
   - English: Removed personal entity defaults, redirected update/issues/about links to `xiaofanliu525-ctrl/MinisPro`, and stopped routing downstream crash reports to the upstream mailbox.

---

## 隐私说明摘要 / Privacy Policy Summary

- 中文：MinisPro 采用本地优先架构——你的 API Key、聊天记录、记忆数据库（`minispro_memory_v2.db`）、思考轨迹、工作区文件与 Linux 沙箱均保存在本机设备中；对话内容仅发送给你自行配置的 AI 服务商端点；本构建中统计接口（`STATS_ENDPOINT` / `STATS_VERSION_KEY`）为空且处于禁用状态。
- English: MinisPro is local-first: your API keys, chat history, memory database (`minispro_memory_v2.db`), thinking traces, workspace files, and Linux sandbox remain on your device; prompts and attachments are transmitted only to the AI provider endpoint you configure; usage statistics (`STATS_ENDPOINT` / `STATS_VERSION_KEY`) are empty and disabled in this build.

---

## 上游与社区链接 / Upstream & Community Links

- 上游仓库 / Upstream repository: <https://github.com/OpenMinis/OpenMinis>
- 社区技能 / Community skills: <https://github.com/OpenMinis/MinisSkills>
- 社区用例 / Community use cases: <https://github.com/OpenMinis/AwesomeMinis>
- 第三方许可证 / Third-party licenses: [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md)
