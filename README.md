# LUTdemo · 安卓图像管线模块

一个**独立**的 Android 图像处理 App：图片导入 → EXIF 读取 → CUBE 3D LUT → 专业调色（光效 / 曲线 / 混色 / 分级 / 质感）→ 文字水印 → 对比预览 → 导出 JPG / PNG。

同时提供一整套移动端修图工作流：**风格配方**（一键完整风格）、**预设导入导出**、**白平衡吸管**、**RGB 直方图**、**撤销 / 重做**、**长按看原图**、**旋转 / 翻转**、**批量导出**、**Gemini AI 自动修图**、**崩溃日志**。

当前版本**不包含**相机通信、联机拍摄、RAW 解码、云端同步（后续可接索尼 A7C 无线传输的 JPG）。

---

## 1. 功能地图

| 工具分页 | 功能 | 参考同类 App |
| --- | --- | --- |
| 预设 | 8 个内置风格配方（LUT + 光效 + 曲线 + 分级 + 颗粒 的完整组合）；当前参数保存 / 载入；预设 JSON 通过 SAF 导出 / 导入 | Lightroom 预设、VSCO 滤镜 |
| 光效 | 曝光（±2 EV）、对比度、高光、阴影、白色色阶、黑色色阶、亮度 | Lightroom「光线」 |
| 曲线 | RGB 总曲线 + 独立红 / 绿 / 蓝通道，最多 8 个控制点，单调三次 Hermite 插值，可拖动、点空白加点、背景带亮度直方图 | Lightroom「色调曲线」 |
| 颜色 | 色温、色调、自然饱和度、饱和度；**白平衡吸管**（点画面中性灰自动反推色温 / 色调） | Lightroom「颜色 / 白平衡」 |
| 混色 | 8 个色系（红橙黄绿青蓝紫洋红）× 色相 / 饱和度 / 明度 | Lightroom「颜色混合」、Snapseed 4.0 HSL |
| 分级 | 阴影 / 中间调 / 高光分别着色（色相 + 饱和度）与平衡 | Lightroom「色彩分级」 |
| 效果 | 颗粒强度 / 颗粒大小、暗角；旋转 90°、水平 / 垂直翻转（非破坏性） | VSCO 颗粒、Lightroom「效果」 |
| LUT | 7 个内置风格（带缩略图预览）、LUT 强度、导入 .cube | 3D LUT 工具 |
| 水印 | 自定义文字 / EXIF 模板，颜色、透明度、字号、边距、位置（左上 / 右上 / 左下 / 右下 / 居中） | Snapseed 文字、Dazz 日期水印 |

预览与导出：

- **分屏对比 / 原图 / 效果** 三种模式，分屏可拖动分割线
- **长按预览看原图**，松手恢复（Lightroom / Snapseed 手势）
- **RGB 直方图** 叠加在预览右上角（可开关），曲线编辑器背景也显示亮度直方图
- **撤销 / 重做**（最多 60 步，滑块连续拖动 / 拖曲线按 450ms 合并成一步）
- **导出**：JPG（质量 0–100，默认 100）/ PNG，可选保留原始 EXIF，写入相册 `Pictures/LUTDemo`
- **批量导出**：相册多选 → 每张套用当前参数导出，页面顶部显示进度，可取消
- **AI 修图**：填入 Gemini 免费 Key，模型看图只回 JSON 参数（含曝光 / 高光 / 阴影 / 白色 / 黑色 / 自然饱和度 / 颗粒等），本机套用出图

## 2. 环境要求

| 项目 | 版本 |
| --- | --- |
| Android 最低版本 | API 29（Android 10） |
| compileSdk / targetSdk | 34 |
| Kotlin | 2.0.21 |
| AGP | 8.5.2 |
| Gradle | 8.7（仓库已带 wrapper） |
| JDK | 17 |

依赖只有 Compose（BOM 2024.09.03）、`androidx.exifinterface`、`kotlinx-serialization-json`，
**没有任何第三方图像处理 SDK**：3D LUT、曲线、混色、分级、颗粒全部是自研像素管线。

## 3. 构建与运行

1. 用 Android Studio 打开本目录，或命令行：
   ```bash
   ./gradlew :app:assembleDebug
   ./gradlew :app:testDebugUnitTest   # 纯 JVM 单元测试，不需要模拟器
   ```
2. 运行 `app` 到 Android 10 及以上的设备 / 模拟器。
3. 应用**不需要任何危险权限**：选图走系统 Photo Picker / SAF，导出走 MediaStore 写入自己创建的条目。
   唯一权限是 `INTERNET`，仅用于可选的 Gemini AI 修图。

## 4. 调色管线

处理顺序（与 Lightroom 的调整顺序基本一致）：

```
解码 + EXIF 旋正
  → 几何变换（旋转 90° / 水平翻转 / 垂直翻转）
  → 3D LUT（三线性插值 + 强度混合）
  → 逐通道色调 LUT：白平衡 → 曝光 → 高光 / 阴影 / 白色 / 黑色 → 对比度 → 亮度 → 总曲线 → 单通道曲线
  → 跨通道颜色：自然饱和度 → 饱和度 → 8 色系 HSL → 色彩分级（阴影 / 中间调 / 高光着色）
  → 胶片颗粒 → 暗角
  → 文字水印
  → 编码 → 写 EXIF → 插入相册
```

实现要点：

- **逐通道色调阶段烘焙成 3 张 256 级 LUT**（`ToneLutBuilder`）：所有只与单通道取值有关的处理（含色调曲线）在渲染前只算一次，逐像素只需三次数组查表，滑块实时预览几乎无额外开销。
- **曲线求值**采用单调三次 Hermite 插值（Fritsch–Carlson，`CurveMath`），控制点之间不会过冲，拖动平滑。
- **8 色系混色**预计算 360×8 的色相权重表（中心 45° 线性衰减、相邻色系平滑重叠），逐像素只做查表 + HSL 换算。
- **颗粒**由整数哈希生成确定性噪声（`GrainEffect`）：同一张图重复导出结果一致；颗粒单元大小按画面短边比例换算，预览与导出原图粗细一致。
- **大图分条处理**：每次只取约 200 万像素到缓冲区，调色查表在循环外只构建一次；颗粒与暗角按全局坐标计算，因此分条处理与整图处理逐像素一致（有单元测试保证）。

## 5. 内置风格配方

| 名称 | 说明 | LUT |
| --- | --- | --- |
| 富士经典 | 暖调胶片 · 微光收尾 | fuji_classic |
| 人像暖肤 | 柔和肤色 · 高光微暖 | portra_warm |
| 电影青橙 | 冷阴影 · 暖高光 | teal_orange |
| 冷调夜蓝 | 压光提蓝 · 暗角氛围 | cinematic_blue |
| 日系通透 | 轻曝光 · 抬阴影 | bright_airy |
| 高反差黑白 | 去色 · 强反差 · 粗颗粒 | bw_contrast |
| 复古港风 | 褪色黑位 · 青影暖光 | sample_warm |
| 莫兰迪 | 低饱和 · 低对比 · 静谧 | 无 |

配方定义在 `core/params/Recipes.kt`，每个配方都是完整的 `EditParams`（可再次序列化为预设）。
应用配方时会保留当前的**水印**与**旋转 / 翻转**设置。

## 6. 放入 CUBE LUT 文件

有两种方式：

**方式 A：内置 assets**

```
app/src/main/assets/luts/*.cube
```

仓库已内置 7 个 17³ 风格 LUT（由通用影调算法合成，非任何厂商官方 LUT）。首次使用时复制到应用私有目录。

**方式 B：运行时从文件选择**

点「LUT」分页里的「从文件导入 .cube」→ 系统文件选择器（SAF）→ 选中任意 `.cube`。
模块会把文件复制到应用私有目录 `files/luts/` 再解析，这样 SAF 的临时授权不会因为重启而失效，
预设里保存的也是这个稳定路径。

支持标准 `.cube` 的子集：`TITLE`、`LUT_3D_SIZE`、`LUT_1D_SIZE`（存在时自动跳过 1D 数据段）、
`DOMAIN_MIN` / `DOMAIN_MAX`、`#` 注释。解析失败会在 Snackbar 里给出具体原因（例如数据行数不匹配）。

## 7. 手工测试清单

1. 启动 App → 「选择图片」挑一张带 EXIF 的 JPG。预览区出现画面，下方显示相机 / 镜头 / 光圈 / 快门 / ISO 摘要。
2. 「预设」→ 点任意风格配方 → 画面整体风格变化；点「撤销」应回到套用前，再点「重做」恢复。
3. 「光效」→ 拉曝光、高光、阴影，观察画面变化；切到「颜色」拉色温 / 色调。
4. 点「吸管」（预览区右上角或颜色分页按钮）→ 在画面里的中性灰 / 白墙点一下 → 色温 / 色调被自动改写。
5. 「曲线」→ 拖动中间控制点向上 / 向下；在空白处点一下新增控制点；切到「红 / 绿 / 蓝」通道拖动；点「重置」恢复恒等。
6. 「混色」→ 选「红」色系，色相 +30 看红色变橙；选「蓝」色系饱和度 -100 看天空变灰；「分级」→ 阴影色相 220、饱和度 40 看暗部泛蓝。
7. 「效果」→ 颗粒强度 50、颗粒大小 60；暗角 40；点「右转 90°」看画面旋转（水印跟随旋转）。
8. 「LUT」→ 点缩略图切换风格、拖动 LUT 强度；「从文件导入 .cube」选一个本地 LUT。
9. 「水印」→ 切到「EXIF 参数」，默认模板应渲染成类似 `ILCE-7C | FE 35mm F1.8 | f/1.8 1/100s ISO100`；把模板改成只留 `{iso}` 再换一张没有 ISO 的图 → 水印自动消失（不报错）。
10. 预览区上方：切换「分屏对比 / 原图 / 效果」，分屏拖动分割线；长按预览临时看原图；左右切换「直方图 开 / 关」。
11. 「导出」→ 选 JPG / PNG、质量、是否保留 EXIF → 提示 `Pictures/LUTDemo/LUT_*.jpg`；在相册查看导出图的 EXIF 是否保留。
12. 「批量导出」→ 选格式与质量 → 系统相册多选图片 → 顶部显示 `批量导出中 x/y`，可点「取消」；完成后提示成功 / 失败张数。
13. 「预设」分页 → 「保存当前」/「载入上次」；「导出预设文件」写一个 JSON 到文件管理器；「导入预设文件」读回。
14. 「AI 修图」→ 首次提示填 Gemini 免费 API Key；保存后分析并自动套用建议参数与 LUT（需要网络与可用 Key）。

## 8. 代码结构

```
core/
├── ImageProcessManager.kt       // 门面：加载 / 导入 LUT / 渲染 / 导出（含线程切换、分条处理）
├── GeometryTransformer.kt       // 旋转 / 翻转位图（预览与导出共用）
├── ExifInfo.kt / ExifReader.kt  // EXIF 数据类与读取
├── BitmapLoader.kt              // 采样解码（防 OOM）+ 按 EXIF 方向旋正
├── lut/                         // CubeLut / CubeLutParser / LutProcessor / BuiltInLuts
├── adjust/
│   ├── ToneLutBuilder.kt        // 白平衡/曝光/影调/对比度/亮度/曲线 → 三通道 256 级 LUT
│   ├── CurveMath.kt             // 单调三次 Hermite 插值 + 查表采样
│   ├── ColorOps.kt              // 自然饱和度/饱和度/8 色系 HSL/色彩分级
│   ├── GrainEffect.kt           // 确定性胶片颗粒
│   ├── WhiteBalancePicker.kt    // 白平衡吸管 → 色温/色调参数反推
│   └── ColorGrader.kt           // 调色总管：编排以上阶段，支持分条带处理
├── image/
│   └── Histogram.kt             // RGB + 亮度 256 级直方图
├── watermark/                   // WatermarkConfig / ExifWatermarkFormatter / WatermarkRenderer
├── export/ImageExporter.kt      // 编码 → 可选写 EXIF → 插入 MediaStore
├── ai/GeminiRetoucher.kt        // Gemini 看画面 → 只回 JSON 参数 → 本机套用
└── params/
    ├── EditParams.kt            // Adjustments + EditParams（全部可序列化）
    ├── ToneCurve.kt             // 四点曲线模型 + 控制点整理（最多 8 点）
    ├── HslAdjustments.kt        // 8 色系混色模型
    ├── ColorGrading.kt          // 色彩分级模型
    ├── Geometry.kt              // 旋转 / 翻转模型
    ├── Recipes.kt               // 8 个内置风格配方
    └── PresetStore.kt           // JSON 序列化（兼容 v1 预设）
ui/
├── MainScreen.kt                // 顶部操作 + 预览 + 工具分页 + 各对话框
├── EditorViewModel.kt           // 状态、撤销重做、防抖渲染、吸管、直方图、批量导出、预设、AI
├── EditorUiState.kt             // UI 状态 + 工具分页枚举
├── sections/                    // 每个工具分页一个文件：Presets/Light/Curve/Color/Hsl/Grading/Effects/Lut/Watermark
├── components/
│   ├── CompareView.kt           // 分屏 / 长按原图 / 吸管取点 / 直方图叠加
│   ├── CurveEditor.kt           // 可交互曲线编辑器
│   ├── HistogramView.kt         // RGB 直方图绘制
│   ├── LutGallery.kt            // 内置 LUT 缩略图画廊
│   └── Controls.kt              // 卡片 / 滑块 / 标签组 / 颜色块
└── theme/Theme.kt
```

## 9. 性能与内存约定

- 预览图长边限制 **1440px**（`ImageProcessManager.PREVIEW_MAX_SIZE`），滑块实时可接受；参数变化经 100ms 防抖后只渲染最新一次。
- 导出按**原图分辨率**处理，只在长边 > 8000px 时兜底降采样；按横条处理（约 200 万像素一条），峰值内存 ≈ 位图 + 一条缓冲（约 8MB）。
- 调色查表（色调 LUT / 色相权重表）每次渲染只构建一次，逐条带复用。
- 预览直方图按步长采样（最多统计约 16 万个像素）；几何变换后的底图在 ViewModel 缓存，滑动滑块时不会重复旋转 / 翻转。
- LUT 解析结果按路径缓存（`ConcurrentHashMap`），不会每次渲染都重新读文件。
- 所有耗时操作在 `Dispatchers.IO` / `Dispatchers.Default`。
- 撤销栈最多 60 步参数快照；450ms 内的连续参数变化合并成一步，避免拖动滑块刷爆内存。

## 10. 水印模板占位符

`{model}` `{make}` `{lens}` `{aperture}` `{shutter}` `{iso}` `{focal}` `{date}`

规则：用 `|` 分段；某段里的占位符**全部**取不到值时整段丢弃；未知占位符原样保留以便发现拼写错误。
字号与边距按图片短边百分比换算，预览与全尺寸导出视觉一致。

## 11. 单元测试

```bash
./gradlew :app:testDebugUnitTest
```

全部为纯 JVM 测试（不依赖模拟器），覆盖：

| 测试类 | 覆盖内容 |
| --- | --- |
| `CubeLutParserTest` | .cube 解析、注释 / BOM、1D 段跳过、DOMAIN、异常数据报错 |
| `ExifWatermarkFormatterTest` | 模板渲染、整段丢弃 / 部分保留、未知占位符、空 EXIF |
| `CurveMathTest` | 恒等表、曲线提亮、单调无过冲、S 曲线、控制点整理与数量上限 |
| `ToneLutBuilderTest` | 中性恒等、曝光 / 对比度 / 高光 / 阴影 / 白色 / 黑色 / 白平衡 / 曲线、全参数单调性 |
| `ColorOpsTest` | 饱和度、自然饱和度保护高饱和、色系 HSL 精确作用范围、色彩分级三区间与平衡、alpha 保留 |
| `GrainEffectTest` | 噪声确定性、零强度、alpha、分条带与整图结果一致 |
| `ColorGraderTest` | 整条管线、count 边界、曝光、暗角、分条带与整图逐像素一致 |
| `WhiteBalancePickerTest` | 偏蓝 / 偏绿 / 中性取样、建议值套用后通道拉平、边界夹取 |
| `HistogramTest` | 通道 / 亮度分箱、采样步长、count 边界、空输入 |
| `PresetStoreTest` | 新字段往返、v1 旧预设兼容、未知字段忽略、最小 JSON |
| `RecipesTest` | 配方 id 唯一、LUT 引用有效、曲线合法、可序列化往返 |

## 12. 边界与已知限制

- 只处理 JPG / PNG（其它能被系统解码的格式顺带可用，但未做测试）；不支持 ARW / RAW。
- 不做相机 Wi-Fi、PTP、蓝牙、FTP、图库管理。
- 导出 PNG 时不写 EXIF（Android 平台对 PNG EXIF 支持有限）。
- 曲线 / 混色 / 分级为 CPU 逐像素实现，24MP 原图导出会慢至数秒级；预览因 1440px + 防抖仍然实时。
- 批量导出逐张顺序处理，取消在下一张开始前生效（当前张会处理完）。
- AI 修图需要自备 Gemini API Key（存本机 SharedPreferences），需要网络；Key 不随预设导出。
- 预设里的 LUT 是私有目录的绝对路径，跨设备导入预设时如果对端没有同名 LUT，该 LUT 会被忽略，其余参数照常生效。
