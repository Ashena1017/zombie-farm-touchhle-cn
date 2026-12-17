# 项目维护交接

核对日期为 2026-12-17。旧交接的 §0–§50 保存在 [历史交接](docs/HANDOVER_HISTORY.md)，其中的路径和构建命令对应迁移前的环境。玩家下载和安装见 [README.md](README.md)。

## 当前发行

[下载 v33fix-astra-signed](https://github.com/Ashena1017/zombie-farm-touchhle-cn/releases/tag/v33fix-astra-signed)。Windows x64 和 Android ARM64 继续使用 v33fix 内置 IPA。Android 内部版本号为 32，沿用原安装证书。两端首次安装默认使用 Astra 星夜农场，升级时保留已有主题。迁移存档见 [README](README.md#下载与版本)。

- Windows 管理器使用 Tauri 和 WebView2，旧 WinForms 面板已停用。固定运行文件的签名清单包含 39 项，玩家的存档、配置和额外 IPA 不参与核验。
- Android 正式包关闭调试，检查 v1、v2、v3 签名和 16 KiB 对齐。Android 的原生兼容界面继续保留。
- 下载验真使用 [Ed25519 公钥](release-ed25519.pub)。安装包、下载清单、签名及离线验签页一同发布。详见[验签步骤](scripts/README.md#发行签名与下载验真)。

| 下载文件 | 大小（字节） | SHA-256 |
| --- | ---: | --- |
| `zombie-farm-windows-x64-v33fix-astra-signed.zip` | 98,832,678 | `80c3e2b2ebd95f6fcf6f46031674b6423bd89d0617d398eab5f62cb0525869ed` |
| `zombie-farm-android-arm64-v33fix-astra-signed.apk` | 102,821,324 | `ea3dd80c52746fa550676d63c1cd705b26a6ece971120595540c7c85891e5557` |

## v33fix-social-large-type 发行记录

Windows x64 和 Android ARM64 使用同一份 v33 中文 IPA，Android 内部版本号为 30。[历史源码](https://github.com/Ashena1017/zombie-farm-touchhle-cn/tree/v33fix-social-large-type)

- 农场左下角的双人图标打开原作社交侧栏。「邻居」可启动离线抓僵尸，结算会增加农场经验。抓僵尸移植自玩家贡献的修复。
- 僵尸相机可保存手动及升级时拍摄的农场照片。Windows 保存到「图片 → ZombieFarm」，Android 保存到系统相册的「ZombieFarm」。
- 「邻居」页用 20 点字号显示社区维护声明、项目地址和群号；Windows 的 iPhone、iPad 布局及 MuMu 的 iPhone 布局已实测。

| 下载文件 | 大小（字节） | SHA-256 |
| --- | ---: | --- |
| `zombie-farm-windows-x64-v33fix-social-large-type.zip` | 98,489,573 | `2f39f3524037f298261ef8bcef20185940bf03f8992b9c4058dfd85a75d258a5` |
| `zombie-farm-android-arm64-v33fix-social-large-type.apk` | 105,199,043 | `497ef38e66f3a7e054f9f7deec3c922a64c19b155fbbcc44cef94a72c1f6aa93` |

## v32fix-new-farm 发行记录

Windows x64 和 Android ARM64 已发布 `v32fix-new-farm`，内置 v32 中文 IPA，Android 内部版本号为 26。[历史源码](https://github.com/Ashena1017/zombie-farm-touchhle-cn/tree/v32fix-new-farm)

- **开新档**。在「存档管理 → 当前存档」选择「开新档」，确认后会自动备份旧农场，下次启动游戏即可重新开始。模拟时间沿用当前设置。要找回原农场，在备份里选择「新建农场前」并还原。
- **Android 版本管理**。新版手机管理器可在跟随配色的列表里切换或删除 IPA。当前内置版受保护，删除其他 IPA 会保留农场和备份。
- **Android 签名提示**。项目测试版显示测试证书的校验结果。玩家版继续核对正式签名。

| 下载文件 | 大小（字节） | SHA-256 |
| --- | ---: | --- |
| `zombie-farm-windows-x64-v32fix-new-farm.zip` | 98,998,148 | `092edc8ef5d18340241cc2fb2fc9a0333a032982178d9ae6e4019409187381f8` |
| `zombie-farm-android-arm64-v32fix-new-farm.apk` | 105,110,870 | `b400c4cc45c2eb6bd6923f078b1306d452d38f56aee1abe5c7a2db3d105c538d` |

Windows 发行包在空目录启动并运行 45 秒通过。MuMu 玩家版从 v25 覆盖升级到 v26，升级前后的主档、管理器设置及模拟器选项 SHA-256 均一致。

## v32fix-save-recovery 发行记录

Windows x64 和 Android ARM64 同步发布 `v32fix-save-recovery`，Android 内部版本号为 25。两端继续使用 v32 中文 IPA。[历史源码](https://github.com/Ashena1017/zombie-farm-touchhle-cn/tree/v32fix-save-recovery)

- Windows 和 Android 的游戏管理会在备份或还原内置游戏的 v14 农场时检查玩家数据和任务进度，识别只写了一部分的存档。
- Windows 的模拟时间文件损坏时，现在可以直接还原有效备份。还原前会把损坏的时钟文件和已有主档保存在该农场的 `Documents/recovery/`。
- Android 的农场主档丢失时，现在会在还原前保留剩余玩家资料、偏好和模拟时间偏移。可在游戏目录的 `zf_backups/<游戏标识>/recovery/` 找到副本。

| 下载文件 | 大小（字节） | SHA-256 |
| --- | ---: | --- |
| `zombie-farm-windows-x64-v32fix-save-recovery.zip` | 98,406,457 | `3d3cd3699aceb2bc620d98ceb74781a04da2390e7e4b8dc3c6279bb45ff594a3` |
| `zombie-farm-android-arm64-v32fix-save-recovery.apk` | 105,108,391 | `51cfe91e5a5b49fce8f67b7c97c589507f9d4f4114c83dd43a2b0f121fa067d0` |

Windows 正式包在空目录解压后通过管理器自检，游戏独立运行了 45 秒。包内管理器拒绝了两份截断存档，并在当前时钟损坏时成功还原了原档及一小时偏移。MuMu 从 Android v24 覆盖安装正式 v25 后，主存档、管理器设置、模拟器选项的 SHA-256 均与升级前一致。

## v32fix 记录

Windows x64 和 Android ARM64 现共用 v32 中文 IPA。原有农场存档可以继续使用。

- 修复旧农场仓库里已经有马戏团旗帜、任务却停在 0/3 的问题。集齐三色旗可领取原游戏的 200 经验。同色旗只算一次，重新进入农场不会重复发奖。
- 修正麦老爹的入侵介绍、机器人关的失败提示与部分节日物品的中文，并修正爱尔兰清泉和旗帜的动画资源路径。
- 两端改进写档与备份。Android 可用有效备份恢复受损的主档。Windows 修正备份排序，并在游戏启动失败时回滚本次快进。

| 下载文件 | 大小（字节） | SHA-256 |
| --- | ---: | --- |
| `zombie-farm-windows-x64-v32fix.zip` | 98,405,051 | `2ba22b6f0eea93ccf651077ad4b3e48df21ab37f94e5070eb1e7546c36486042` |
| `zombie-farm-android-arm64-v32fix.apk` | 105,108,086 | `c274f18b6e019f0c3efcfb5baaeaa480dd8301ed07d470ed3c531663ea0fb5fe` |

Windows 便携 ZIP 在空目录解压后，管理器自检通过，游戏窗口运行 45 秒并记录到 CPU 模拟启动。Android 正式包在 MuMu 从 v23 同签名覆盖到 v24，已核对已安装 APK、主存档、模拟器选项和管理器设置。独立 QA 包通过 85 项设备检查。 [历史源码](https://github.com/Ashena1017/zombie-farm-touchhle-cn/tree/v32fix)

## v31fix-time-reset 记录

Windows x64 和 Android ARM64 共用 v31 中文 IPA。用过「快进并启动」后，在管理器的「模拟时间」处选择「重置为当前时间」并确认，即可清零累计偏移。游戏使用 IPA 声明的初始方向。[历史源码](https://github.com/Ashena1017/zombie-farm-touchhle-cn/tree/v31fix-time-reset)

- Android 内部版本号为 23。APK 共 105,093,448 字节，SHA-256 `0189aef6d6249d3eea49bfc5c8736008fc3158bcf47fad1ae7f597bd2c486c3d`。MuMu 从 v22 同签名覆盖安装，64 项设备检查通过。实测取消时保留两小时偏移，确认后归零，并成功横屏启动游戏、返回管理器。升级和测试前后的存档 SHA-256 一致。
- Windows ZIP 共 98,402,368 字节，SHA-256 `19066e7ea141054439cf9e3ecd391aff8842c3eb89bac2c8eaa9d6514d9676be`。管理器后台将 7,200 秒偏移清零后读回一致，存档校验通过。便携包解压后游戏独立运行 45 秒通过。

## v31fix-mobile-layout 记录

Android ARM64（内部版本号 22）与 Windows x64 共用 v31 中文 IPA。Android 在竖屏使用底部导航，横屏使用左侧导航。手机布局来自 `windows/launcher/ui/android.css`。Android 8.0 及以上且系统 WebView 105 及以上使用 Tauri 界面，其余受支持设备使用原生兼容界面。[历史源码](https://github.com/Ashena1017/zombie-farm-touchhle-cn/tree/v31fix-mobile-layout)

- Android APK 共 105,301,720 字节，SHA-256 为 `8e72aa53dbb2d255955c89c4161ef737f4bd99089a78a3c2509753adb5fecd49`。MuMu Android 15 验证了同签名更新、手机布局、游戏启动与返回，64 项设备检查通过。
- Windows ZIP 共 98,981,683 字节，SHA-256 为 `6ff9fd60dda7a34d580ea15984669c7d1f95c8ecb6c7b1adafc4b383b8a67c7c`。解压后独立启动运行 45 秒通过。

## v31fix-tauri 记录

[v31fix-tauri](https://github.com/Ashena1017/zombie-farm-touchhle-cn/tree/v31fix-tauri) 提供 Android ARM64（versionCode 21）和 Windows x64。Android 与 Windows 从 windows/launcher/ui/ 构建同一套页面。Android 的 Rust 命令入口在 windows/launcher/src/lib.rs，ManagerPlugin.java 复用 ZfStorage 和旧版外观偏好。ManagerActivity 在 Android 8 和 WebView 105 及以上启动 MobileManagerActivity，其余设备沿用原生页面。

- Android ARM64 APK 共 105,297,997 字节，SHA-256 为 `fc0d2fdcad0c3706ff78cf343437bc34233890cc6599fb9a3dc144d750e617a8`。使用原签名，MuMu Android 15 从上版覆盖安装后存档哈希一致。设备通过 64 项检查，并连续两次从游戏返回管理器后重新启用启动按钮。
- Windows x64 ZIP 共 98,980,214 字节，SHA-256 为 `0a51eb63738a19e1144f6a920c2b34ca881f68f0931f85a96949b9ba0219e040`。便携包解压到独立目录后，游戏独立运行 45 秒通过。

## v31fix-appearance 记录

[v31fix-appearance](https://github.com/Ashena1017/zombie-farm-touchhle-cn/tree/v31fix-appearance) 提供 Windows x64 ZIP 和 Android ARM64 APK（`versionCode` 20）。继续使用 v31 内置 IPA。

Windows 游戏管理改用 Tauri 和 WebView2，缩短打开管理器的等待时间。WebView2 无法启动时会打开兼容界面。Windows 和 Android 都新增「外观」，可跟随系统、选浅色或深色，并选用七种预设强调色或自定义颜色。

Windows 修复损坏的额外 IPA 误用内置游戏存档的问题，并加快设置保存和批量删除备份。Android 减少导入 IPA 时的重复读取，内部版本号为 20，可直接覆盖安装旧版。

- Windows ZIP 共 98,397,748 字节，SHA-256 为 `95ED1A7EF57F0A5BB311D2D671F05656E36583148DA0E471C9651C4725C0AF2E`。WebView2 与兼容界面均通过实测，解压后游戏独立运行 45 秒。
- Android APK 共 97,379,758 字节，SHA-256 为 `AE811884151E0B819E0DDBADFF711FE19B5615E079F72662C130EE076EE2F191`。MuMu Android 15 上通过 64 项设备检查，覆盖安装前后存档哈希一致。

## v31 关于与内置 IPA 校验

[v31fix-notice](https://github.com/Ashena1017/zombie-farm-touchhle-cn/tree/v31fix-notice) 当时提供 Windows x64 ZIP 和 Android ARM64 APK（`versionCode` 19）。两端内置 `内置中文版·v31fix·开源免费.ipa`，SHA-256 为 `cfa750f4cba8d5acf0923c595ca3c257b0617c2cafed7d4ee08f4bc37d689e65`。

- 启动图在原加载时间内显示「本整合版免费 · 请勿购买」。首页头像的农场选择页在停服说明下指向「设置 → 关于」。首页「关于」在设置画面上显示原游戏创建的单按钮 `UIAlertView`。上半区使用游戏传入的标题、版本、作者和工作室署名，「中文整合与维护」单列社区整合版的免费开源声明、项目地址和 QQ 群。点框内原确认按钮回到设置的原滚动位置。进入农场后的「设置 → 帮助」仍可查看原帮助。
- 两端单独校验内置 IPA 的固定文件名与 SHA-256，允许额外安装和选择其他 IPA。缺失或被替换时提示可能为改版。Android 还检查已安装 APK 的内置资产，可从通过校验的资产恢复本地副本。原始 IPA、v30 与 v31 的补丁和恢复方法见 [IPA 记录](zombie_farm_ipa/README.md)。
- 原 IPA 使用 iPhone OS 5.1 SDK，最低系统版本为 3.0。「关于」原文和 `Ok` 取自游戏创建的提示框，深色面板、社区分栏及按钮外观由本项目绘制，尚无原机同页截图可用于外观比对。Windows（iPhone、iPad 画幅）和 MuMu Android 15 已验证框外触摸被拦截、确认后恢复原设置位置、重复开启和退出；实图见本机 `_analysis/dumps/splash-v31/about-alert-iphone-dialog.png`、`about-alert-ipad-dialog.png` 与 `android-alert-open.png`。

- Windows x64 ZIP 共 95,585,585 字节，SHA-256 为 `3CC579B37FBFE32596239FB55B3AF0E7C91BA6BB8F8FCCF443B4A2610ABE4706`。解压后独立启动 45 秒通过。
- Android ARM64 APK 共 97,370,611 字节，SHA-256 为 `B75116E5B3D4B55F7E89650820D987F530C8A2B2A12BA274162F690160144E9D`。正式签名、设备升级与存档核对通过。Android 管理器通过 50 项设备检查，共用模拟器通过 70 项 Rust 库测试。

## 上一版记录

[v30fix-notice 源码](https://github.com/Ashena1017/zombie-farm-touchhle-cn/tree/v30fix-notice) 对应 Android `versionCode` 18。这一版裁小三张位图字体，去掉仓库出售详情的重复正文绘制，并在查询 IPA 文件属性时直接读取目录。[IPA 补丁记录](zombie_farm_ipa/README.md)

- Windows ZIP 的 SHA-256 为 `3B3DDBB73ACE535133768D37C50130E081565932421280801B117CBE43462178`。
- Android APK 的 SHA-256 为 `FC68ED878A77D135977A67787141CEBED91E77D07741CF4D76863A2C609DEDD2`。

- Windows Release 的 `Image::from_bytes` 对三张字体的 PNG 字节执行 RGBA 解码和像素预乘。同进程交替测量，预热 4 轮，每版取 40 组三张合计耗时的中位数，v29 为 51.294 ms，v30 为 3.782 ms。计时不包含磁盘、ZIP 解压、纹理上传或游戏绘制。三张图的 366 个字形均逐像素相同。
- Windows ZIP 已通过解压独立启动和管理器自检。69 项 Rust 库测试和使用 v30 IPA 的列表回归通过。MuMu Android 15 从 v17 覆盖安装 v18 后，首次启动前的存档 SHA-256 一致，39 项设备检查全部通过。
- 两端均实测打开仓库「瞬间成熟」详情，显示完整三行正文和两个按钮。点「卖出」进入 10 金币确认框，取消后库存仍为 ×2。

## v29 记录

[v29fix-maintenance 源码](https://github.com/Ashena1017/zombie-farm-touchhle-cn/tree/v29fix-maintenance) 包含管理器设置保存、备份恢复、启动校验和高倍率合成修复。Android `versionCode` 为 17。两端共用带标题水印的 v29fix-notice IPA。

- Windows ZIP 的 SHA-256 为 `7B5DCD5972A378B36B5A4930EAF9CBD94CC7F90ED09CAEDB431601C43CD795F4`。新 EXE 的指纹已同步到管理器。解压包通过独立启动，两个不同 app ID 的设置切换和无效倍率输入通过 WinForms 实测。
- Android APK 的 SHA-256 为 `519D40BC0BAA57AA1D3A77A8589406083EB51E1EBA91EDCA2AB848D6E4095979`。MuMu Android 15 从 v16 覆盖升级后，首次运行前的存档 SHA-256 与升级前一致。已实测进入农场、返回管理器和跨日快进预览。39 项设备回归通过。API 21 的排序兼容性通过 DEX 检查，待旧系统真机复测。
- 共用模拟器通过 68 项库测试和使用实际 IPA 的列表回归。Windows iPad ×6、限 60 帧、同一测试档的画面提交次数，标题阶段每秒约 9.8 提至 16.6，进入农场后约 8.5 提至 12.9。性能日志、设备截图与测试输出在 `_analysis/dumps/maintenance-v17/`。

## 前序修复

- 两端包含最高 ×6、15 脑子购买九种农场主、变异与入侵队列滑动修复，以及僵尸相机拍照后的免费开源声明。
- 本版修复冷启动主菜单「设置」、游戏内帮助闪退和农场主头像页卡住。帮助页先显示声明、项目地址和 QQ 群 `1185712984`，往下可读原帮助。头像页可选择本地农场并返回，原「其他农场」联网服务已停运。
- Android 新安装默认 iPhone ×3（1440×960）。商店异常黑框曾由受影响玩家实测确认修复，未解锁物品的黑色剪影是原游戏表现。
- 离线版暂无游戏内农场改名入口。Windows 可在启动管理器的环境中设置 `TOUCHHLE_ZOMBIE_FARM_PLAYER_NAME` 覆盖显示名。存档仍保存原名称。

上一版 `v29fix-help-profile` 的场景实测在本机 `_analysis/dumps/help-profile-20261121/`。公开归档见[历史交接 §50](docs/HANDOVER_HISTORY.md#50-交接后追加2026-11-21帮助与农场主界面修复发布)。

## 源码入口

| 涉及范围 | 文件或目录 |
|---|---|
| Windows 管理器 | [Tauri 宿主](windows/launcher/)、[页面](windows/launcher/ui/)、[后台命令](windows/ManagerWorker.ps1)、[存档与设置](windows/GameManager.ps1)。使用 [Play-Windows.bat](Play-Windows.bat) 启动。 |
| Android 管理器 | [org.touchhle.android](touchHLE/touchHLE-fork/android/app/src/main/java/org/touchhle/android)，从 `ManagerActivity.java`、`ZfStorage.java`、`ZfIpa.java`、`ZfSave.java` 查起。打包配置在 [app/build.gradle.kts](touchHLE/touchHLE-fork/android/app/build.gradle.kts)。 |
| 共用模拟器与游戏适配 | [touchHLE-fork/src/](touchHLE/touchHLE-fork/src)。ZFR 的 Objective-C 消息处理从 [zombie_farm.rs](touchHLE/touchHLE-fork/src/objc/messages/zombie_farm.rs) 进入，相机、购买、菜单分别在 [zombie_farm/](touchHLE/touchHLE-fork/src/objc/messages/zombie_farm)。 |
| IPA 补丁与水印 | [IPA 工具](tools/README.md)、[IPA 文件和补丁记录](zombie_farm_ipa/README.md) 与 [_build_notice_ipa.py](tools/_build_notice_ipa.py)。 |
| 构建和发行校验 | [scripts/](scripts/README.md)。 |
| 专项验证和取证 | [_analysis/README.md](_analysis/README.md)、[专项报告](_analysis/reports)、[技术参考](TECHNICAL.md)、[变更记录](process.md)。 |

正式游戏 bundle ID 是 `com.playforge.ZombieFarm.ZFR`。Windows 测试存档在 `run/windows/touchHLE/touchHLE_sandbox/com.playforge.ZombieFarm.ZFR/Documents/saveGame.bin2`，偏好文件在 `run/windows/`。管理器读取 `zombie_farm_ipa/`，模拟器通过 `run/windows/zombie_farm_ipa` 下的 NTFS 目录联接读取同一批文件。更换 IPA 的 bundle ID 会同时切换设置和存档目录。

本机已有运行环境。新检出或移动项目目录后，用一份与当前校验值对应的 Windows ZIP 初始化，再双击 `Play-Windows.bat`。初始化会修正项目迁移后指向旧位置的 IPA 联接。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File windows\Initialize-Runtime.ps1 -ZipPath "C:\path\to\downloaded-release.zip"
```

## 构建与核验

以下命令从仓库根目录运行。当前 fork 基于上游 `fa3d09511d471f505e41abed7c535e4dfbd7c59c`。新检出先用 Python 3.12 或更新版和 Git 运行 `python scripts/restore_vendor.py`，脚本按提交或 SHA-256 恢复六组原生依赖。已有 Boost 源码归档时可传 `--boost-archive <tar.gz>`。目标目录需为空，可用 `--vendor <目录>` 异地验证。本机已安装依赖的工作区可直接构建。[依赖来源与校验值](scripts/restore_vendor.py)

2026-11-25 在独立检出中恢复完整原生依赖后，Windows x64 成功编译，便携包解压后进入游戏窗口，CPU 仿真运行 45 秒。Android ARM64 测试 APK 完成 43 项 Gradle 任务，通过包内 IPA、ABI、NDK 运行库、默认设置、应用 ID、版本和签名检查。新编译的 SDL 库使用 NDK 27 的非阻塞传感器轮询接口 `ALooper_pollOnce`。

### Windows x64

1. 修改含中文的 PowerShell 脚本后，用 `scripts/_ensure_bom.ps1` 检查编码和语法，再执行管理器自检。
2. 修改 Rust 后关闭本地游戏，运行增量构建。脚本识别已配置的 x64 开发者终端，或用 `vswhere` 查找带 C++ 工具链的 Visual Studio。也可用 `-VsDevCmd` 指定入口。成功构建的 EXE 安装到 `run/windows/touchHLE/touchHLE.exe`。确定用于 Windows 打包的 EXE 后，用其 SHA-256 更新 `windows/GameManager.ps1` 的 `$script:PinnedExeSha256`。
3. 打包脚本使用 `windows/touchHLE_options.txt`、空 sandbox 和共用 IPA 生成便携 ZIP。它在临时目录核验 `SHA256SUMS.txt` 并启动解压后的游戏，验证通过后把 ZIP 写入 `dist/windows/`。说明书模板在打包脚本里。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\_ensure_bom.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File windows\GameManager.ps1 -SelfTest
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\_build_fork_now.ps1
Get-FileHash -Algorithm SHA256 -LiteralPath run\windows\touchHLE\touchHLE.exe
# 校验值同步后再打包。仅改管理器可直接打包。
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\_build_release.ps1 -CommunityBuild
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\_verify_layout.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\_verify_layout_match.ps1
```

在其他 Windows 开发机上，可从已配置 MSVC 的 x64 开发者终端进入 `touchHLE/touchHLE-fork/`，运行 `cargo build --release --locked --bin touchHLE`。将默认目标目录下的 `target/release/touchHLE.exe` 安装到本机运行目录，再更新校验值。

### Android ARM64

使用 JDK 17、Gradle 8.11.1、Android SDK Platform 36、NDK 27.2.12479018 和 Rust Android ARM64 工具链。本机用 `_build_android_local.ps1`，可通过 `-AndroidSdk`、`-Jdk` 和 `-Gradle` 指定工具路径。其他环境配置好工具链后可直接调用 `_build_android.ps1`。Gradle 和 Windows 打包脚本共用 `release.json` 指定的内置 IPA。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\_build_android_local.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\_verify_android_package.ps1
```

产物在 `dist/android/touchHLE-zombiefarm-android-arm64-fixed.apk`。正式更新需提高 `versionCode` 并使用原发布证书签名。Gradle 读取 `ANDROID_KEYSTORE_PATH`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS` 和 `ANDROID_KEY_PASSWORD`，正式构建会校验发布签名，测试包使用独立签名。打包脚本通过 Android SDK 的 `apksigner` 和 `aapt` 核对候选包的实际证书、应用 ID、启动入口、版本号与 ABI，再替换发行文件。使用其他测试证书时传 `-TestBuild`，APK 单独写入 `dist/android/test/`。设备验证从官方包覆盖安装、启动与读档开始。

### 准备发行

1. 按改动选场景实测。菜单相关覆盖冷启动设置、帮助滚动与返回、头像页选择与返回。渲染相关记录 Android 设备、系统版本和 GPU，区分 MuMu 与真机结果。涉及共用适配时记录两端各自的验证范围。
2. Windows ZIP 使用单一顶层目录，记录两端最终附件的大小和 SHA-256。更新[发行清单](release.json)中的 IPA 文件名、大小、哈希、版本和累计补丁参数，然后核对两端的包内内容、签名和标题水印。清单随新的 Windows 便携包分发。
3. 使用个人 `git-hosting` 技能核对提交范围，并把 tag 指向与附件对应的源码提交。上传后回读校验两个资产，公开后核对 `releases/latest` 和 README 下载链接。发布证据的目录结构可参照 `_analysis/dumps/release-help-profile-20261121/`。

## 后续维护

- 保留两端最近一次实测的版本、设备与场景。Android 的界面或渲染修复尽量在报告问题的真机复测，尤其是昼夜 FBO、商店空文字纹理和列表裁剪。
- 维护当前发行信息时更新本页和 README 下载区。历史根因与长日志按对应问题补进 `_analysis/reports/`，旧交接的编号继续用于查档。
