# 构建与校验脚本

从项目根目录运行。完整的依赖和发版步骤见[维护交接](../HANDOVER.md#构建与核验)。

| 任务 | 脚本 |
|---|---|
| 新检出恢复原生依赖 | [restore_vendor.py](restore_vendor.py)，用 Python 3.12+ 和 Git 恢复锁定的源码及许可证。可用 `--vendor` 指定空目录，`--boost-archive` 复用现有压缩包。 |
| Windows 增量编译 | [`_build_fork_now.ps1`](_build_fork_now.ps1)，安装到 `run/windows/touchHLE/` |
| Windows 管理器 | [build.ps1](../windows/launcher/build.ps1)，用 Cargo 构建内嵌页面的 Tauri EXE，安装到 `windows/游戏管理.exe` |
| Windows 打包 | [`_build_release.ps1`](_build_release.ps1)，构建管理器及 `dist/windows/zombie-farm-windows-x64.zip`；测试包可用 `-OutputDir` 指定独立目录 |
| Android 构建 | [`_build_android_local.ps1`](_build_android_local.ps1) 使用本机工具链，[通用入口](_build_android.ps1) 接受另外配置的工具链 |
| Windows 包校验 | [`_verify_release.ps1`](_verify_release.ps1) 解压并试运行，附 `-LayoutOnly` 时只做静态检查，正式候选再加 `-ExpectedSigned` 强制核验 Ed25519 清单 |
| Android 包校验 | [`_verify_android_package.ps1`](_verify_android_package.ps1) 检查应用 ID、管理器入口、版本号、签名证书、IPA、ARM64 库和默认设置。新构建还逐库核验 ARM64 ELF 和 APK 的 16 KiB 页对齐。核验同版本号的维护候选可传 `-Require16K`，历史包可传 `-ExpectedVersionCode`。 |
| 本机目录校验 | [`_verify_layout.ps1`](_verify_layout.ps1) 核对 Windows 运行目录和 IPA 联接 |
| PowerShell 脚本检查 | [`_ensure_bom.ps1`](_ensure_bom.ps1)，附 `-CheckOnly` 时只读 |

Windows 初始化脚本在 [windows/Initialize-Runtime.ps1](../windows/Initialize-Runtime.ps1)。IPA 工具和专题诊断分别见 [tools](../tools/README.md) 和 [_analysis](../_analysis/README.md)。

Android 使用 SDK Platform 36、NDK 27.2.12479018 和 JDK 17。使用自己的测试证书时，给构建入口传 `-TestBuild`，输出在 `dist/android/test/`。QA 的应用 ID 为 `org.touchhle.zombiefarm.qa`，可与正式包共存。传 `-WithDeviceTests` 同时构建设备测试套件。正式包沿用已有发布证书，构建时需通过 Gradle 配置中列出的环境变量提供签名。

在仓库根目录运行 `_analysis/_test_android_manager.ps1 -Serial SERIAL` 可在连接的 Android 设备上运行隔离的存档、备份和管理器测试。打包后可运行 `scripts/_verify_android_package.ps1 -TestBuild -ApkPath PATH` 核验 QA 包的签名、内置 IPA 和 ARM64 库的 16 KiB 对齐。

从 Android 内部版本号 32 开始，玩家 APK 同时要求 v1、v2 和 v3 签名通过，并继续核对原发行证书。项目测试版使用独立证书和独立包名。

### 发行签名与下载验真

正式版使用 [Ed25519 公钥](../release-ed25519.pub) 和 [签名工具](release_signatures.py)。需要 Python 3.11+、`cryptography>=40`、Windows 本机签名身份及已有的双端工具链。无发行密钥时用 `_build_release.ps1 -CommunityBuild` 构建个人 Windows 包。工作区的 `windows/游戏管理.exe` 保留源码目录布局，正式 ZIP 内的管理器由 `-SignedDistribution` 另行构建。

```powershell
$dir = "dist/candidates/" + (Get-Content -Raw -Encoding UTF8 release.json | ConvertFrom-Json).tag
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/_build_release.ps1 -OutputDir $dir
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/_build_android_local.ps1 -OutputDir $dir
python scripts/release_signatures.py sign-downloads $dir
python _analysis/_test_release_signatures.py $dir --browser
```

最后一项需要 Python Playwright 和 Edge，去掉 `--browser` 可仅跑 Windows 与签名回归。Windows 打包时写入 `release-files.json` 和 `release-files.sig`，覆盖固定运行文件。启动前会先检查管理代码和运行库，再由管理器校验内置游戏、模拟器和其余资源。配置、存档、备份及额外 IPA 不参与比对。Windows 内置的 `SHA256SUMS.txt` 描述首次解压的初始内容，包含之后允许修改的配置。

`sign-downloads` 会再次检查两个候选包，生成 `release-downloads.json`、`release-downloads.sig` 和内嵌清单及签名的 `verify-download.html`。发布时与 ZIP、APK 一起提供。改名不影响验签，重新压缩或签名后须重新核验并签署。已下载文件也可以用可信检出中的公钥和脚本离线核对，清单与同名 .sig 放在一起。

```powershell
python scripts/release_signatures.py verify ./release-downloads.json ./download.zip ./download.apk
```

验签页须从项目主页独立获取。Windows EXE 没有 Authenticode 证书，应用内自检无法单独证明被整体替换的程序可信。签名只证明文件与项目发布时的字节一致，无法阻止他人原样转卖。
