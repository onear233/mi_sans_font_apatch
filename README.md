# MiSans VF for LineageOS 24 (Android 17) & APatch 0.14.0

专为 **LineageOS 24 (Android 17)** 与 **APatch 0.14.0** 打造的 **MiSans 可变字体（v4.009）系统级模块**，以及配套的 **Material Design 3 交互式字重调节 App**。

---

## 特性亮点

### 1. APatch 字体模块（`module/`）
- **原生适配 Android 15 / 16 / 17**：动态修补设备原厂 `/system/etc/font_fallback.xml` 与兼容层 `/system/etc/fonts.xml`，不硬编码覆盖系统配置，保留原厂 `Roboto`、`NotoSansCJK`、`NotoSerifCJK` 与 `NotoColorEmoji` 作为安全回退。
- **单文件可变字体（`MiSansVF.ttf`）**：精确映射 `100`–`900` 字重到 MiSans `wght` 轴（`150`–`700`），避免生僻字缺字与 Zygote 预加载异常。
- **OTA 自动重修补**：每次开机在 `post-fs-data` 阶段校验原厂 XML 与字重配置签名，LineageOS 更新或修改字重后自动重新生成并挂载，自带 XML 完整性校验防卡开机。
- **持久字重配置**：优先读取 `/data/adb/misans_weight.conf`（模块升级不丢失），其次读取 `/data/adb/modules/misans_los24/weight.conf`。

### 2. 配套 Material Design 3 App（`app/`）
- **遵循 Material Design 3 规范**：支持 Android 12–17 **Material You 动态取色（Dynamic Color）**、Edge-to-Edge 全面屏沉浸布局、`LargeTopAppBar` 折叠顶栏、M3 卡片/滑块/`FilterChip` 预设/确认弹窗与 `Snackbar`。
- **真实可变字体实时预览**：直接读取设备上的 `/system/fonts/MiSansVF.ttf`（未重启前可从模块目录缓存读取），拖动滑块时实时渲染 `Bold / Medium / Regular / Light` 真实字重效果。
- **快捷预设 + 全局偏移 + 9 档精调**：
  - 内置 4 组预设：**纤细清爽（290）**、**原版标准（330）**、**饱满默认（380）**、**醒目偏粗（415）**；
  - 支持 **全局联动微调（-80 ~ +80）**；
  - 默认展示 4 个核心字重（`W300 / W400 / W500 / W700`），可一键展开全部 9 档（`W100–W900`）逐档微调（支持 `±5` 步进按钮）。
- **一键保存并重启生效**：通过 APatch `su` 原子写入 `/data/adb/misans_weight.conf` 与模块 `weight.conf`，清空缓存并可一键确认重启设备生效。

---

## 使用方法

1. **刷入字体模块**：
   - 使用 `python scripts/build_module.py` 打包模块 ZIP（或从 GitHub Actions Artifacts 下载），在 **APatch Manager → 模块** 中刷入并重启。
   - 若 APatch 0.14.0 启用了元模块挂载架构，请确认已安装 `meta-overlayfs` 或 `meta-hybrid_mount`。
   - 建议将 LineageOS **设置 → 壁纸和样式** 中的系统字体保持为 **默认（Default）**。
2. **安装并授权配套 App**：
   - 安装编译好的 APK（`MiSans 字重`），在 **APatch Manager → 超级用户** 中为本应用（`io.github.onear233.misans`）授予 Root 权限。
   - 打开 App，选择预设或拖动滑块实时预览满意的字重 → 点击 **保存配置** → 点击 **重启生效**。

---

## 本地构建

### 打包 APatch 模块 ZIP
```bash
python3 scripts/build_module.py
# 输出至 dist/MiSans-LOS24-APatch-v4.009-r3.zip
```

### 构建配套 Android App
需要 JDK 17/21 与 Android SDK（`compileSdk = 36`）：
```bash
cd app
./gradlew assembleDebug
# 或构建体积压缩后的 Release APK：
./gradlew assembleRelease
```

---

## 目录结构

```text
.
├── module/                  # APatch 0.14.0 / LineageOS 24 字体模块源码
│   ├── system/fonts/        # MiSansVF.ttf (v4.009)
│   ├── customize.sh         # 刷入时动态修补脚本
│   ├── post-fs-data.sh      # 开机挂载前自动检测配置与 OTA 变更
│   ├── patch_fonts.sh       # font_fallback.xml / fonts.xml 动态修补器
│   ├── weight.conf          # 默认字重映射表
│   └── module.prop
├── app/                     # Kotlin + Jetpack Compose + Material 3 配套应用
├── scripts/
│   └── build_module.py      # 模块一键打包与校验脚本
└── .github/workflows/
    └── build.yml            # GitHub Actions 自动构建模块 ZIP 与 APK
```
