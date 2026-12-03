# IPA 工具

| 工作 | 入口 |
|---|---|
| 读取 IPA 的 Mach-O、Objective-C 方法和区段 | [audit_zfr_ipa.py](audit_zfr_ipa.py) |
| 查看带注解的反汇编和跨引用 | [annot_disasm.py](annot_disasm.py)、[value_xref.py](value_xref.py) |
| 回放某一版二进制补丁 | 对应的 `patch_zfr_*.py`。版本与作用见[技术参考](../TECHNICAL.md#62-历代-patcher-与验证器)。 |
| 从最初的 unsigned IPA 重建当前 IPA | [cumulative_ipa.py](cumulative_ipa.py) 和[已生成的累计差分及校验值](../zombie_farm_ipa/README.md) |
| 从带水印的 v29 重建 v30 字体与弹窗改动 | [patch_zfr_v30.py](patch_zfr_v30.py) |
| 从 v30 重建 v31 的启动灰字 | [patch_zfr_v31.py](patch_zfr_v31.py)，使用 Windows 微软雅黑、Pillow 12.3.0 和 zlib 1.3.2 |
| 从 v32 移植玩家贡献的「抓僵尸」 | [patch_zfr_v33.py](patch_zfr_v33.py) 读取有校验指纹的玩家 APK 或 IPA，并保留原版相机入口。 |
| 维护标题页水印 | [_make_notice_texture.py](_make_notice_texture.py)、[_build_notice_ipa.py](_build_notice_ipa.py) |

工具使用 Python 3。反汇编功能使用 Capstone，水印工具使用 Pillow 和 Windows 微软雅黑字体。当前维护环境已验证 Python 3.14 和 Capstone 5.0.9 的读取与反汇编。需要依赖时可在虚拟环境执行 `python -m pip install capstone Pillow`。

从仓库根目录选择一份已有 IPA 进行只读检查。

```powershell
$ipa = Join-Path 'zombie_farm_ipa' ((Get-Content -LiteralPath release.json -Raw -Encoding UTF8 | ConvertFrom-Json).ipa.name)
python tools/audit_zfr_ipa.py $ipa
python tools/annot_disasm.py meth ZFGuiLayer showRateIt --ipa $ipa --sub 9
```

历史补丁的输入 IPA、输出路径和参数以对应脚本为准。v29 的补丁参数可用 `python tools/patch_zfr_b2_v29.py --help` 查看。独立验证需要本机已有对应版本的两个 IPA，脚本入口见[验证工具索引](../_analysis/README.md)。

水印脚本共用 `_analysis/dumps/release-assets/MainMenuBG.notice.png`。先恢复 v29fix 原包，再运行 `python tools/_make_notice_texture.py` 和 `python tools/_build_notice_ipa.py`。正式文件名对应固定的输入和输出指纹。已有 IPA 和报告内容一致时会保留，内容冲突时会报错。试验其他水印时，用新文件名输出，报告生成在旁边。

```powershell
python tools/_build_notice_ipa.py --texture trial.png --output trial.ipa
```

累计差分工具使用 Python 3.14 的标准库 `compression.zstd`。从原始 IPA 和当前完整 IPA 重新生成差分时，在仓库根目录运行以下命令。

```powershell
python tools/cumulative_ipa.py create
```

工具将 ZIP 成员按原顺序和元数据改存为无压缩格式，以原始包的内容为 Zstandard 前缀生成差分，然后完整回放并核对目标 IPA 的 SHA-256。生成和应用都可以用 `--output` 指定另一位置。已有同名文件内容相同会保留，内容不同时命令会终止。
