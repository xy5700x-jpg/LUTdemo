# LUTdemo · 安卓图像管线模块

一个**独立**的 Android 图像处理模块 Demo：图片导入 → EXIF 读取 → CUBE 3D LUT → 基础调色 → 文字水印 → 对比预览 → 导出 JPG / PNG。

当前版本**不包含**相机通信、联机拍摄、RAW 解码、网络请求（后续再接索尼 A7C 无线传输的 JPG）。

---

## 1. 环境要求

| 项目 | 版本 |
| --- | --- |
| Android 最低版本 | API 29（Android 10） |
| compileSdk / targetSdk | 34 |
| Kotlin | 2.0.21 |
| AGP | 8.5.2 |
| Gradle | 8.7 |
| JDK | 17 |

依赖只有 Compose（BOM 2024.09.03）、`androidx.exifinterface`、`kotlinx-serialization-json`，
**没有任何第三方图像处理 SDK**，3D LUT 与调色均为自研像素管线。

## 2. 构建与运行

1. 用 Android Studio 打开本目录（或 `./gradlew assembleDebug`，首次需要一个可用的 Gradle 8.7）。
   仓库只带了 `gradle/wrapper/gradle-wrapper.properties`，如果本机没有 wrapper，执行一次
   `gradle wrapper`（或让 Android Studio 自动同步）即可生成 `gradlew` 与 wrapper jar。
2. 运行 `app` 到 Android 10 及以上的设备/模拟器。
3. 应用**不需要任何权限**：选图走系统 Photo Picker / SAF，导出走 MediaStore 写入自己创建的条目。

## 3. 放入 CUBE LUT 文件

有两种方式：

**方式 A：内置 assets（推荐用于测试链路）**

```
app/src/main/assets/luts/sample_warm.cube
```

已经内置一个 17³ 的暖调示例 LUT，点界面上的「示例 LUT」按钮即可加载。
你可以把自己的 `.cube` 放进 `assets/luts/`，然后按同样方式调用
`ImageProcessManager.importLutFromAssets("luts/你的文件.cube")`。

**方式 B：运行时从文件选择**

点「选择 LUT」→ 系统文件选择器（SAF）→ 选中任意 `.cube`。
模块会把文件复制到应用私有目录 `files/luts/` 再解析，这样 SAF 的临时授权不会因为重启而失效，
预设里保存的也是这个稳定路径。

支持标准 `.cube` 的子集：`TITLE`、`LUT_3D_SIZE`、`LUT_1D_SIZE`（存在时自动跳过 1D 数据段）、
`DOMAIN_MIN` / `DOMAIN_MAX`、`#` 注释。解析失败会在 Snackbar 里给出具体原因（例如数据行数不匹配）。

## 4. 测试流程

1. 启动 App → 「选择图片」挑一张带 EXIF 的 JPG（手机拍的即可）。
2. 预览区出现画面，下方一行显示相机 / 镜头 / 光圈 / 快门 / ISO 摘要。
3. 「示例 LUT」→ 画面立刻出现暖调；拖动「LUT 强度」把它调到 0%，画面应回到接近原图。
4. 拖动亮度 / 对比度 / 饱和度 / 色温 / 色调 / 暗角滑块，画面实时刷新（约 100ms 防抖）。
5. 水印面板切到「EXIF 参数」，模板默认 `{model} | {lens} | {aperture} {shutter} {iso}`，
   应该看到类似 `ILCE-7C | FE 35mm F1.8 | f/1.8 1/100s ISO100` 的文字。
   把模板改成只留 `{iso}`，再换一张没有 ISO 的图片 → 水印自动消失（不报错）。
   切到「自定义文字」可输入任意文字，并调整颜色 / 透明度 / 字号 / 边距 / 位置。
6. 预览区上方切换「分屏对比 / 原图 / 效果」，分屏模式下可左右拖动分割线。
7. 「导出」→ 选 JPG（质量滑块）或 PNG → 导出。
   成功后会提示 `Pictures/LUTDemo/LUT_*.jpg`，在系统相册里能看到。
   打开导出文件的详情，若勾选了「保留原始 EXIF」，相机 / 镜头 / 光圈等参数仍在。
8. 「保存预设」/「载入预设」验证参数序列化（内部是 `files/preset.json`）。

## 5. 代码结构

```
core/
├── ImageProcessManager.kt      // 对外唯一门面：加载 / 导入 LUT / 渲染 / 导出（含线程切换）
├── ExifInfo.kt                 // EXIF 数据类 + 各种可读文本（f/1.8、1/100s、ISO100…）
├── ExifReader.kt               // 用 androidx ExifInterface 读 EXIF / 方向
├── BitmapLoader.kt             // 采样解码（防 OOM）+ 按 EXIF 方向旋正
├── lut/
│   ├── CubeLut.kt              // LUT 数据结构（size / domain / RGB 数据）
│   ├── CubeLutParser.kt        // .cube 文本解析
│   └── LutProcessor.kt         // 3D LUT 三线性插值 + 强度混合（纯 CPU，就地处理 IntArray）
├── adjust/
│   └── ColorGrader.kt          // 亮度→对比度→饱和度→色温→色调→暗角，单遍像素循环
├── watermark/
│   ├── WatermarkConfig.kt      // 水印配置（可序列化）
│   ├── ExifWatermarkFormatter.kt // EXIF 模板渲染，缺字段自动隐藏
│   └── WatermarkRenderer.kt    // Canvas/Paint 绘制文字水印
├── export/
│   └── ImageExporter.kt        // 编码 → 可选写 EXIF → 插入 MediaStore 相册
└── params/
    ├── EditParams.kt           // 全部参数（LUT 路径/强度、调色、水印），@Serializable
    └── PresetStore.kt          // JSON 序列化 / 文件读写
ui/
├── MainScreen.kt               // Demo 页面
├── EditorViewModel.kt          // 状态 + 防抖渲染 + 导出
├── EditorUiState.kt
├── components/CompareView.kt   // 分屏对比（拖动分割线）
├── components/Controls.kt      // 卡片 / 滑块 / 标签组 / 颜色块
└── theme/Theme.kt
```

## 6. 性能与内存约定

- 预览图长边限制 **1440px**（`ImageProcessManager.PREVIEW_MAX_SIZE`），滑块拖动实时可接受。
- 导出图长边限制 **4096px**（`EXPORT_MAX_SIZE`），超出部分按 2 的幂采样，避免 OOM。
- 像素处理使用 `IntArray` 就地运算，峰值内存 ≈ 位图 ×2；导出时用 `inMutable` 复用解码后的位图。
- LUT 解析结果按路径缓存（`ConcurrentHashMap`），不会每次渲染都重新读文件。
- 所有耗时操作在 `Dispatchers.IO` / `Dispatchers.Default`，参数变化经 100ms 防抖后取最新的一次。

## 7. 水印模板占位符

`{model}` `{make}` `{lens}` `{aperture}` `{shutter}` `{iso}` `{focal}` `{date}`

规则：用 `|` 分段；某段里的占位符**全部**取不到值时整段丢弃；未知占位符原样保留以便发现拼写错误。

## 8. 边界

- 只处理 JPG / PNG（其它能被系统解码的格式顺带可用，但未做测试）。
- 不支持 ARW / RAW。
- 不做相机 Wi-Fi、PTP、蓝牙、FTP、画廊。
- 导出 PNG 时不写 EXIF（Android 平台对 PNG EXIF 支持有限）。
