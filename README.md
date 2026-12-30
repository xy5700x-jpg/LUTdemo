# LUTdemo · 安卓图像管线模块

一个**独立**的 Android 图像处理 App：图片导入 → EXIF 读取 → CUBE 3D LUT → 专业调色（光效 / 曲线 / 混色 / 分级 / 质感）→ 文字水印 → 对比预览 → 导出 JPG / PNG。

同时提供一整套移动端修图工作流：**风格配方**（一键完整风格）、**参考图追色**、**局部蒙版**（线性渐变 / 径向 / 画笔）、**细节**（锐化 / 清晰度 / 去雾 / 降噪）、**胶片氛围**（辉光 / 漏光 / 柔焦 / 色差）、**裁剪 / 拉直 / 透视矫正**、**修复笔**、**留白画框 + EXIF 文字**、**命名快照**、**草稿自动保存**、**预设 / 分享包 zip 导入导出**、**白平衡吸管**、**RGB 直方图**、**撤销 / 重做**、**长按看原图**、**批量套用 / 导出**、**Gemini AI 自动修图**、**RAW 导入**（DNG / ARW / CR2 / CR3 / NEF / RAF / ORF / RW2 等）、**崩溃日志**。

当前版本**不包含**相机通信、联机拍摄、非 DNG RAW 的原生解拜耳（DNG 已原生解拜耳）、视频 LUT、云端同步、Ultra HDR（后续可接索尼 A7C 无线传输的 JPG）。

---

## 1. 功能地图

| 工具分页 | 功能 | 参考同类 App |
| --- | --- | --- |
| 预设 | 14 个内置风格配方（LUT + 光效 + 曲线 + 分级 + 颗粒 的完整组合）；**参考图追色**；**命名快照**（套用 / 批量套用 / 删除）；当前参数保存 / 载入；预设 JSON 与 **zip 分享包**（含 LUT）通过 SAF 导出 / 导入 | Lightroom 预设 / 版本、VSCO 滤镜、像素蛋糕追色 |
| 光效 | 曝光（±2 EV）、对比度、高光、阴影、白色色阶、黑色色阶、亮度 | Lightroom「光线」 |
| 曲线 | RGB 总曲线 + 独立红 / 绿 / 蓝通道，最多 8 个控制点，单调三次 Hermite 插值，可拖动、点空白加点、背景带亮度直方图 | Lightroom「色调曲线」 |
| 颜色 | 色温、色调、自然饱和度、饱和度；**白平衡吸管**（点画面中性灰自动反推色温 / 色调） | Lightroom「颜色 / 白平衡」 |
| 混色 | 8 个色系（红橙黄绿青蓝紫洋红）× 色相 / 饱和度 / 明度 | Lightroom「颜色混合」、Snapseed 4.0 HSL |
| 分级 | 阴影 / 中间调 / 高光分别着色（色相 + 饱和度）与平衡 | Lightroom「色彩分级」 |
| 局部 | **线性渐变 / 径向（椭圆，可反向）/ 画笔** 三种蒙版；每个蒙版独立设置曝光、对比度、色温、色调、饱和度、自然饱和度；可在预览上点按取点 / 叠加笔触 | Lightroom 蒙版、Snapseed 局部 / 画笔 |
| 细节 | 锐化（USM）、清晰度（中灰加权局部对比度）、去雾（暗通道近似，负值加雾）、降噪（边缘保持 3×3） | Lightroom / Snapseed 细节与结构 |
| 效果 | 颗粒强度 / 颗粒大小、暗角 | VSCO 颗粒、Lightroom「效果」 |
| 胶片 | 辉光（高光溢出）、漏光、柔焦、色差（径向 RGB 偏移） | Lightroom Glow、VSCO 胶片氛围 |
| 画框 | 留白画框（白 / 米 / 黑 / 棕，宽度可调）+ 底部 EXIF 参数文字（模板、字号、颜色、留白高度） | 拍立得边框、作品集留白 |
| 裁剪 | 交互式裁剪框（拖四角 / 整体移动 / 三分线 / 比例 1:1、4:5、3:2、16:9、原图）、拉直 -45°..45°（自动放大不露黑角）、水平 / 垂直透视矫正、旋转 90°、水平 / 垂直翻转 | Snapseed 透视、Lightroom 裁剪 / 几何 |
| 修复 | 本地克隆修复笔：点按污点自动从 2.6 倍半径外取样并羽化覆盖，可撤销 / 清空 | Snapseed 修复、Lightroom 移除（本地版） |
| LUT | **29 个内置风格**（胶片 / 电影 / 日系 / 氛围 / 黑白 五类，分类筛选 + 当前照片缩略图）、LUT 强度、导入 .cube | 3D LUT 工具、VSCO 滤镜 |
| 水印 | 自定义文字 / EXIF 模板，颜色、透明度、字号、边距、位置（左上 / 右上 / 左下 / 右下 / 居中） | Snapseed 文字、Dazz 日期水印 |
| 导入 RAW | 支持 **DNG / ARW / CR2 / CR3 / NEF(NRW) / RAF / ORF / RW2 / PEF / SRW** 等常见 RAW；**DNG 原生解码**（CFA 拜耳去马赛克 / 3 通道 LinearRaw、无损 JPEG、线性化表、色彩矩阵），其它 RAW 解析容器元数据（机型 / 镜头 / 光圈 / 快门 / ISO / 焦距 / 时间）并提取内嵌最高分辨率 JPEG 预览 | Lightroom 移动版 RAW 导入 |

预览与导出：

- **分屏对比 / 原图 / 效果** 三种模式，分屏可拖动分割线
- **长按预览看原图**，松手恢复（Lightroom / Snapseed 手势）
- **RGB 直方图** 叠加在预览右上角（可开关），曲线编辑器背景也显示亮度直方图
- **撤销 / 重做**（最多 60 步，滑块连续拖动 / 拖曲线按 450ms 合并成一步）
- **导出**：JPG（质量 0–100，默认 100）/ PNG，可选保留原始 EXIF，写入相册 `Pictures/LUTDemo`；**未做任何编辑且导出格式与原图一致时直接无损复制原文件字节**（不重新压缩）；有编辑时按原图分辨率渲染，仅内存不足时兜底降采样并提示
- **批量导出**：相册多选 → 每张套用当前参数导出，页面顶部显示进度，可取消；快照列表里「批量」可直接把某个快照套到多张图
- **RAW 导入**：顶部「导入 RAW」通过系统文件选择器选 RAW 文件；预览下方显示 `RAW · 类型 · 画幅 · 原生解码 / 内嵌预览` 与拍摄参数摘要；导出 JPEG 时用解析到的拍摄参数补齐 EXIF
- **草稿自动保存**：参数 / 图片变化 800ms 后自动写入 `files/draft.json`，下次启动询问是否恢复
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
**没有任何第三方图像处理 SDK**：3D LUT、曲线、混色、分级、颗粒、DNG 无损 JPEG 解码 / 去马赛克 / 色彩矩阵、RAW 容器解析全部是自研实现。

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
解码 + EXIF 旋正（DNG：原生解拜耳 / LinearRaw + 色彩矩阵；其它 RAW：提取内嵌最高清 JPEG 预览）
  → 修复笔（源图坐标，局部克隆）
  → 几何变换：裁剪 → 拉直（cover 放大）→ 透视矫正 → 90° 旋转 / 翻转
  → 3D LUT（浮点三线性插值 + 强度混合）
  → 逐通道浮点色调表：白平衡 → 曝光 → 高光 / 阴影 / 白色 / 黑色 → 对比度 → 亮度 → 总曲线 → 单通道曲线
  → 跨通道颜色（浮点）：自然饱和度 → 饱和度 → 8 色系 HSL → 色彩分级（阴影 / 中间调 / 高光着色）
  → 局部蒙版：线性渐变 / 径向 / 画笔（按全局坐标逐像素加权）
  → 漏光 → 胶片颗粒 → 暗角
  → 单次 8bit 量化 + 8×8 Bayer 有序抖动（整个调色阶段只量化这一次）
  → 空间滤波：降噪 → 清晰度 → 去雾 → 辉光 → 柔焦 → 锐化 → 色差（条带 + halo 行）
  → 文字水印 → 留白画框 + EXIF 文字
  → 编码 → 写 EXIF → 插入相册（无编辑同格式时直接复制原文件字节）
```

实现要点：

- **尽量无损的全链路**：
  - **导入**：DNG 直接解原始数据（CFA 拜耳去马赛克 / LinearRaw 三通道），JPG / PNG 等按原图分辨率解码，不做 `inSampleSize` 采样；预览才限 1440px。
  - **调色**：色调表（`ToneLutBuilder.buildFloat`，4097 级浮点表）、LUT 三线性插值、ColorOps（饱和度 / HSL / 分级）、漏光 / 颗粒 / 暗角 / 局部蒙版全部在 `FloatArray`（0..1）上计算（`FloatColorPipeline`），中间不落 8bit；整段流程只在最后量化一次，并叠加 8×8 Bayer 有序抖动避免渐变断层。
  - **导出**：未做任何编辑（`EditParams.isIdentity`）且原图是 JPG / PNG、导出格式一致、勾选保留 EXIF 时，直接把原文件字节复制到相册（保留原文件名以外的全部字节，含 EXIF / ICC），结果标记 `losslessCopy`；有编辑时按原分辨率加载并渲染，只有全尺寸解码真的抛出 `OutOfMemoryError` 才退到长边 2048 重新解码，并在界面明确提示「已降采样保存」。
  - **格式提示**：JPEG 本身有损（即使质量 100）；需要数学上无损请导出 PNG（无编辑同格式时 PNG 同样走原文件字节复制）。
- **逐通道色调阶段烘焙成 3 张 4097 级浮点表**（`ToneLutBuilder`）：所有只与单通道取值有关的处理（含色调曲线）在渲染前只算一次，逐像素只需三次浮点查表 + 线性插值，滑块实时预览几乎无额外开销。
- **曲线求值**采用单调三次 Hermite 插值（Fritsch–Carlson，`CurveMath`），控制点之间不会过冲，拖动平滑。
- **8 色系混色**预计算 360×8 的色相权重表（中心 45° 线性衰减、相邻色系平滑重叠），逐像素只做查表 + HSL 换算。
- **颗粒**由整数哈希生成确定性噪声（`GrainEffect`）：同一张图重复导出结果一致；颗粒单元大小按画面短边比例换算，预览与导出原图粗细一致。
- **大图分条处理**：每次只取约 200 万像素到缓冲区，调色查表在循环外只构建一次；颗粒、暗角、漏光、局部蒙版都按全局坐标计算，因此分条处理与整图处理逐像素一致（有单元测试保证）。
- **空间滤波**（`SpatialEffects`）：清晰度 / 去雾 / 辉光 / 柔焦共用一次大半径盒式模糊，锐化 / 降噪共用一次 3×3 盒式模糊，水平用前缀和、垂直用滑动窗口，复杂度与半径无关；大图按条带 + halo 行处理，内存只多一条带缓冲。
- **局部蒙版**（`MaskMath` + `LocalMaskApplier`）：权重是归一化坐标的解析函数（渐变投影 / 椭圆距离 / 笔触距离场），完全可序列化、无需位图 mask；每个蒙版把曝光 / 对比度 / 色温 / 色调烘焙成 4097 级浮点表按权重插值（旧整数兼容路径仍为 256 级）。
- **几何变换**（`GeometryTransformer`）：裁剪矩形归一化保存；拉直按旋转后覆盖画幅计算放大倍率；透视用 `Matrix.setPolyToPoly` 四点映射，越界区域自然裁掉不露黑边。
- **修复笔**（`HealProcessor`）：每个修复点只读写局部小块，先快照源区域再羽化混合，目标与源重叠时不会「自己污染自己」。
- **参考图追色**（`ColorMatcher`）：参考图解码到 96px 统计均值 / 亮度标准差 / 平均饱和度，按亮度比推曝光（EV）、按 R-B 差推色温、按 G 偏差推色调、按标准差比推对比度、按饱和度比推饱和度，结果全部夹到 ±100。
- **RAW 解析**：DNG 由 `DngDecoder` 直接解原始数据——`LosslessJpegDecoder` 纯 Kotlin 解 SOF3 无损 JPEG（单分量 CFA 与 3 分量交织 LinearRaw，2..16bit），支持 Strip / Tile、未压缩 8/16bit、`LinearizationTable`、`DefaultCropSize`、`BlackLevel` / `WhiteLevel`、`AsShotNeutral` / `AsShotWhiteXY`、`ColorMatrix1/2` / `ForwardMatrix1/2` 双光源插值、`CameraCalibration`、`AnalogBalance`、`BaselineExposure`，按 DNG 规范做 Bradford 色适应到 D50，CFA 用 Malvar-He-Cutler 5×5 去马赛克。其它 RAW 由 `RawContainer` 解析容器元数据：TIFF 系（CR2 / NEF / ARW / ORF / RW2 / PEF / SRW）走 IFD 树；CR3 解 ISO BMFF 里的 `CMT1` / `CMT2`；RAF 的拍摄参数由内嵌预览 JPEG 的 EXIF 补齐；预览统一按 JPEG 段结构扫描，挑最大的一张 8bit 基线 / 扩展 / 渐进 JPEG（SOF3 无损数据段会被跳过），25MB 的 ARW 在桌面 JVM 约 30ms。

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
| 金色年代 | 柯达金暖调 · 褪色怀旧 | kodak_gold |
| 霓虹夜行 | 蓝紫阴影 · 洋红高光 | neon_night |
| 沙丘 | 暖沙褐 · 低饱和去蓝 | dune_sand |
| 镰仓夏日 | 青蓝海风 · 明亮低饱和 | seaside_blue |
| 银盐纪实 | 硒调黑白 · 粗颗粒强反差 | bw_selenium |
| 梅子奶油 | 粉紫柔光 · 奶油高光 | plum_cream |

配方定义在 `core/params/Recipes.kt`，每个配方都是完整的 `EditParams`（可再次序列化为预设）。
应用配方时会保留当前的**水印**、**裁剪 / 几何**与**修复 / 局部蒙版**设置。

## 6. 内置 LUT 与自定义 LUT

### 内置风格（29 个，按 5 类）

所有内置风格都由 `tools/generate_luts.py` 生成：在 **OKLab 感知均匀色彩空间**里依次做
白平衡 → 分色相带 HSL（肤色 / 绿植 / 蓝天可单独调整，带色度门限避免灰区被误伤）→
整体饱和度（高光滚降去饱和）→ 单调三次曲线 + 黑位抬升 / 高光褪色 →
阴影 / 高光分离染色（权重随亮度平滑变化，纯黑纯白不被染色）→ 色域映射（超界只收缩彩度，不硬裁剪）。
黑白风格改用通道混合器 + 曲线 + 纸基染色（硒调 / 蓝晒等）。
目标是让肤色、高光与暗部的过渡贴近真实胶片 / 电影调色，而不是把整张图染一层颜色。

**胶片（9 个）**

| 名称 | 风格说明 | 文件 |
| --- | --- | --- |
| 富士经典 | Classic Chrome · 冷影低饱和 | `fuji_classic.cube` |
| 人像暖肤 | Kodak Portra · 柔和暖肤 | `portra_warm.cube` |
| 柯达400 | Ultramax 400 · 暖调浓郁 | `kodak_400.cube` |
| 柯达金200 | Gold 200 · 金色怀旧 | `kodak_gold.cube` |
| 富士400H | Pro 400H · 清冷通透 | `fuji_400h.cube` |
| 富士200 | Superia · 绿调日常 | `superia_200.cube` |
| 钨丝800T | CineStill 800T · 青蓝夜景 | `cinestill_800t.cube` |
| 富士Velvia | Velvia 50 · 艳丽风光 | `velvia_50.cube` |
| 爱克发200 | Agfa Vista · 暖红怀旧 | `agfa_vista.cube` |

**电影（7 个）**

| 名称 | 风格说明 | 文件 |
| --- | --- | --- |
| 电影青橙 | 冷影暖肤 · 经典电影对比 | `teal_orange.cube` |
| 冷调夜蓝 | 夜景 · 深蓝低饱和 | `cinematic_blue.cube` |
| 黑客绿调 | 矩阵 · 冷绿高反差 | `matrix_green.cube` |
| 霓虹夜色 | 蓝紫阴影 · 洋红高光 | `neon_night.cube` |
| 沙丘沙金 | 暖沙 · 低饱和去蓝 | `dune_sand.cube` |
| 童话粉彩 | 粉彩 · 高亮低对比 | `wes_pastel.cube` |
| 八十年代 | 复古暖调 · 紫红暗部 | `eighties.cube` |

**日系（5 个）**

| 名称 | 风格说明 | 文件 |
| --- | --- | --- |
| 通透日系 | 通透 · 抬阴影奶白高光 | `bright_airy.cube` |
| 镰仓海风 | 海风 · 青蓝明亮低饱和 | `seaside_blue.cube` |
| 森林绿意 | 橄榄绿 · 低对比森系 | `forest_green.cube` |
| 牛奶白 | 极简高亮 · 奶白低饱和 | `milk_white.cube` |
| 梅子奶油 | 粉紫 · 奶油柔光 | `plum_cream.cube` |

**氛围（4 个）**

| 名称 | 风格说明 | 文件 |
| --- | --- | --- |
| 温暖日常 | 暖阳 · 温柔日常 | `sample_warm.cube` |
| 港风复古 | 港风 · 褪色暖黄绿 | `hk_retro.cube` |
| 雾霾蓝 | 灰蓝 · 低饱和冷静 | `dusty_blue.cube` |
| 日落暖橘 | 日落 · 橙粉金光 | `sunset_orange.cube` |

**黑白（4 个）**

| 名称 | 风格说明 | 文件 |
| --- | --- | --- |
| 高反差黑白 | Tri-X · 强反差银盐 | `bw_contrast.cube` |
| 柔和银盐 | HP5 · 柔和细腻灰阶 | `bw_soft.cube` |
| 硒调暖黑 | 硒调 · 紫棕暖黑 | `bw_selenium.cube` |
| 蓝晒黑白 | 蓝晒 · 普鲁士蓝 | `bw_cyan.cube` |

内置 `.cube` 位于 `app/src/main/assets/luts/`，首次使用时复制到应用私有目录。
`BuiltInLuts.kt` 的 `VERSION` 记录内容版本：升级 LUT 内容后首次启动会自动覆盖私有目录里的旧文件，
用户自己导入的其它 `.cube` 不受影响。

新增 / 调整风格：

```bash
# 1. 编辑 tools/generate_luts.py 里的 LUTS（id / 名称 / 分类 / 说明 / 参数）
# 2. 重新生成 assets/luts/*.cube 与 BuiltInLuts.kt（需要 numpy）
python3 tools/generate_luts.py --report
# 3. 校验仓库中的生成结果是否最新（CI 也会跑这一步）
python3 tools/generate_luts.py --check
```

### 自定义 LUT

点「LUT」分页里的「从文件导入 .cube」→ 系统文件选择器（SAF）→ 选中任意 `.cube`。
模块会把文件复制到应用私有目录 `files/luts/` 再解析，这样 SAF 的临时授权不会因为重启而失效，
预设里保存的也是这个稳定路径。

支持标准 `.cube` 的子集：`TITLE`、`LUT_3D_SIZE`、`LUT_1D_SIZE`（存在时自动跳过 1D 数据段）、
`DOMAIN_MIN` / `DOMAIN_MAX`、`#` 注释。解析失败会在 Snackbar 里给出具体原因（例如数据行数不匹配）。

## 7. RAW 支持

Android 系统没有开放 RAW 解拜耳 API，第三方解拜耳库又多是带 JNI 的大型原生库；本模块的 DNG 解码器、无损 JPEG 解码器、RAW 容器解析全部是纯 Kotlin 自研实现（`core/raw/`，**不引入任何新依赖**）。

**DNG 原生解码**（`DngDecoder` + `LosslessJpegDecoder`）

| 能力 | 说明 |
| --- | --- |
| 图像类型 | CFA 拜耳（Photometric=32803，2×2 常规 RGGB 类阵列）与 LinearRaw（Photometric=34892，3 通道线性 RGB）；主图在 IFD0 或 SubIFD 均可，SubIFD 自动继承 IFD0 上的 DNG 公共标签 |
| 采样 | Strip / Tile；未压缩 8/16bit；无损 JPEG（SOF3，Compression=7）单分量与 3 分量交织，按 SOS 的 Td 高半字节选 DC Huffman 表，支持 2..16bit 精度、predictor 1..7、restart interval、FF00 去填充 |
| 线性化 | `LinearizationTable`（把 8bit / 12bit 存储索引映射为线性值），之后按 `BlackLevel` / `WhiteLevel` 归一化 |
| 裁剪 / 电平 | `BlackLevel`（单值 / 3 通道 / 2×2 repeat 按 CFA 位置平均）、`WhiteLevel`、`DefaultCropOrigin` / `DefaultCropSize` |
| 色彩 | 按 DNG 规范第 6 章：`ColorMatrix1/2`、`CameraCalibration1/2`、`ForwardMatrix1/2` 按 CalibrationIlluminant 色温倒数插值；由 `AsShotNeutral` 迭代求白点或取 `AsShotWhiteXY`（缺省 D65）；`AnalogBalance`；Bradford 色适应到 D50；`BaselineExposure` 归一化进矩阵；最后转线性 sRGB → sRGB 编码（8×8 抖动） |
| 去马赛克 | Malvar-He-Cutler 5×5；非 RGGB 排列自动求偏移平移 |
| 方向 / 预览 | TIFF Orientation 1..8 由 `RawLoader` 旋正；预览按 2 的幂因子盒式降采样（CFA 块内按颜色分别平均，LinearRaw 块内逐通道平均），全尺寸导出不采样 |

**其它 RAW 容器**

| 系列 | 格式 | 元数据来源 | 预览来源 |
| --- | --- | --- | --- |
| 开放 / TIFF 系 | DNG（回退路径）、CR2、NEF / NRW、ARW、ORF、RW2、PEF、SRW 等 | TIFF IFD + Exif IFD（DNG 额外读 `DefaultCropSize`） | 整文件扫描最大内嵌 JPEG |
| 佳能 CR3 | CR3（ISO BMFF） | `moov` 内 `CMT1`（IFD0）与 `CMT2`（Exif IFD） | 整文件扫描最大内嵌 JPEG |
| 富士 RAF | RAF | 内嵌预览 JPEG 的 EXIF（没有时留空） | 整文件扫描最大内嵌 JPEG |

**工作方式**

1. 「导入 RAW」走 SAF 文件选择器（`*/*`，兼容各家文件管理器对 RAW MIME 的差异），文件先复制到应用缓存临时目录再 mmap，解析完立即删除，不需要存储权限。
2. 元数据：机型、镜头、光圈、快门、ISO、焦距、拍摄时间、方向。DNG 原生解码成功时预览区下方显示 `RAW · DNG · 原生解码 W×H`；走内嵌预览时显示 `RAW · 类型 · 画幅 W×H · 内嵌预览 W×H`。
3. 预览：DNG 先尝试原生解码（预览长边 1440px 级别，按 2 的幂因子降采样）；失败或其它 RAW 则扫描文件里所有结构完整的 8bit JPEG（基线 / 扩展 / 渐进），按 SOF 像素数从大到小依次尝试解码，第一张能解码的作为编辑底图；像素方向优先取预览 JPEG 自带的 EXIF Orientation，没有 EXIF 时取 RAW 容器的方向。
4. 导出：DNG 重新按原分辨率原生解码走完整调色管线；其它 RAW 重新提取同尺寸预览走完整管线。导出 JPEG 时，如果源图 EXIF 读不到（RAW 容器），就用解析出的拍摄参数补齐 `Make / Model / LensModel / FNumber / ExposureTime / ISO / FocalLength / DateTimeOriginal`（`ExifInterface` 对 `FNumber` / `ExposureTime` 要求十进制字符串，代码里专门做了小数格式化）。
5. 导出/预览共用 `RawLoader.load(maxSize)`：预览 1440px；导出传 `null` 表示不采样，只有全尺寸解码 OOM 才退到长边 2048 并提示降采样。

**实测样本**（真实文件仅本地验证、不提交到仓库）

| 样本 | 结果 |
| --- | --- |
| iPhone 11 DNG（Lightroom 6.3.1 由 HEIC 转换，19MB） | SubIFD 为主图：LinearRaw 3 通道 8bit、208×208 Tile 无损 JPEG ×300、LinearizationTable 256 级、ColorMatrix1 + AsShotWhiteXY；原生解码 4032×3024（桌面 JVM 约 0.9s）、预览 2016×1512（约 0.75s），色彩与 dcraw 参考一致 |
| Leica M8 DNG（10MB） | 165 条 Strip 8bit 未压缩 CFA + LinearizationTable + AsShotNeutral + Standard Light A 标定；按规范做光源色适应后输出 3916×2634（裁剪自 3920×2638），色彩与 dcraw 参考一致 |
| 合成夹具（`tools/make_test_dng.py`） | CFA 未压缩 / 无损 JPEG predictor 1/4；LinearRaw 3 通道 8bit + 线性化表 + Tile 3 分量无损 JPEG（三个分量各用不同的 Huffman 表）；均与 dcraw 交叉验证一致 |
| 其它 RAW（ARW / CR2 / CR3 / NEF / RAF 等） | 元数据与内嵌预览提取沿用 v2.2 逻辑（Sony ARW 扫描 32ms，Canon CR2 / Nikon NEF / Canon CR3 元数据与预览尺寸见 v2.2 记录） |

**边界**

- DNG 原生解码覆盖常见的 2×2 CFA 与 3 通道 LinearRaw、Compression 1/7、8–16bit 无损 JPEG；遇到其它 Photometric（如 4 通道、浮点）、其它压缩、非 2×2 CFA 等情况会返回失败并**回退到内嵌 JPEG 预览**（不会白屏）。
- 非 DNG 的 RAW（ARW / CR2 / CR3 / NEF / RAF / ORF / RW2 等）仍是「容器解析 + 内嵌预览」，不做原生解拜耳：色彩观感来自机内渲染，分辨率受预览限制（例如部分 ARW 只内嵌 1616×1080）。
- 少量 RAW 转换工具导出的 DNG 如果既无法原生解码又没有内嵌 JPEG 预览，会提示「无法解析该 RAW 文件」。
- Sigma X3F 未找到标准 JPEG 预览时同样会提示无法解析。
- RAW 不支持批量导出（系统 Photo Picker 不会列出 RAW），也不支持参考图追色直接选 RAW。

## 8. 手工测试清单

1. 启动 App → 「选择图片」挑一张带 EXIF 的 JPG。预览区出现画面，下方显示相机 / 镜头 / 光圈 / 快门 / ISO 摘要。
2. 「预设」→ 点任意风格配方 → 画面整体风格变化；点「撤销」应回到套用前，再点「重做」恢复。
3. 「光效」→ 拉曝光、高光、阴影，观察画面变化；切到「颜色」拉色温 / 色调。
4. 点「吸管」（预览区右上角或颜色分页按钮）→ 在画面里的中性灰 / 白墙点一下 → 色温 / 色调被自动改写。
5. 「曲线」→ 拖动中间控制点向上 / 向下；在空白处点一下新增控制点；切到「红 / 绿 / 蓝」通道拖动；点「重置」恢复恒等。
6. 「混色」→ 选「红」色系，色相 +30 看红色变橙；选「蓝」色系饱和度 -100 看天空变灰；「分级」→ 阴影色相 220、饱和度 40 看暗部泛蓝。
7. 「效果」→ 颗粒强度 50、颗粒大小 60；暗角 40；点「右转 90°」看画面旋转（水印跟随旋转）。
8. 「LUT」→ 切换分类 Chip（胶片 / 电影 / 日系 / 氛围 / 黑白）筛选缩略图；点缩略图切换风格（共 29 个，缩略图由当前照片实时套 LUT 生成），状态行显示中文名与风格说明；拖动 LUT 强度；点「原图」取消；「从文件导入 .cube」选一个本地 LUT。
9. 「水印」→ 切到「EXIF 参数」，默认模板应渲染成类似 `ILCE-7C | FE 35mm F1.8 | f/1.8 1/100s ISO100`；把模板改成只留 `{iso}` 再换一张没有 ISO 的图 → 水印自动消失（不报错）。
10. 预览区上方：切换「分屏对比 / 原图 / 效果」，分屏拖动分割线；长按预览临时看原图；左右切换「直方图 开 / 关」。
11. 「导出」→ 选 JPG / PNG、质量、是否保留 EXIF → 提示 `Pictures/LUTDemo/LUT_*.jpg`；在相册查看导出图的 EXIF 是否保留。
12. 「批量导出」→ 选格式与质量 → 系统相册多选图片 → 顶部显示 `批量导出中 x/y`，可点「取消」；完成后提示成功 / 失败张数。
13. 「预设」分页 → 「保存当前」/「载入上次」；「导出预设文件」写一个 JSON 到文件管理器；「导入预设文件」读回。
14. 「AI 修图」→ 首次提示填 Gemini 免费 API Key；保存后分析并自动套用建议参数与 LUT（需要网络与可用 Key）。
15. 「裁剪」→ 拖四角 / 拖框内移动；点「1:1」「16:9」看框按比例变化；拉「旋转角度」看画面放大填满无黑角；拉透视滑块看梯形矫正；左右转 90°、翻转后确认水印 / 画框位置正确。
16. 「修复」→ 开启修复模式，点画面上的小污点 / 亮斑 → 被旁边纹理覆盖；调半径后点别处；「撤销上一个」「全部清除」有效；修复后再裁剪 / 旋转，修复位置跟随对齐。
17. 「局部」→ 添加「线性渐变」，曝光 +50，看画面一侧变亮、平滑过渡；添加「径向」，点「点画面设置中心」后在预览点主体中心，看主体独立提亮 / 压暗；添加「画笔」，在画面上点几笔叠加提亮；关闭「已启用」看该蒙版失效。
18. 「细节」→ 锐化 80、清晰度 40、去雾 20、降噪 30 分别看边缘 / 通透度 / 噪点变化；全部归零后画面应恢复。
19. 「胶片」→ 辉光 60、漏光 50、柔焦 30、色差 40 分别看高光溢出、右上角暖光、整体柔化、边缘色边。
20. 「画框」→ 开启画框，选白色 / 黑色、调边框宽度与底部留白，底部出现 `机型 | 光圈 快门 ISO` 参数文字；导出后画布尺寸应包含画框。
21. 「预设」→「选择参考图，自动追色」挑一张暖调照片，看曝光 / 色温 / 色调 / 对比 / 饱和度被自动改写；「保存当前为快照」→ 改一堆参数 → 点快照「套用」应完整回到快照状态；对快照点「批量」可直接多选导出。
22. 「预设」→「导出分享包 zip」/「导入分享包 zip」：换一台设备（或清数据后）导入应自动带上 LUT；未打包 LUT 时只恢复参数。
23. 调色后直接杀掉 App 再启动 → 弹出「恢复上次的编辑？」，点「恢复」应回到上次的参数与图片；点「放弃」不再提示。
24. 全部新参数组合后导出 24MP 大图，确认无 OOM、耗时在数秒级、预览与导出观感一致；导出成功后相册里的图片尺寸应等于原图分辨率（而不是 1440px）。
25. 「导入 RAW」→ 在系统文件选择器选一个 `.dng` / `.arw` / `.cr2` / `.cr3` / `.nef` / `.raf` 文件 → 预览区下方出现 `RAW · 类型 · 原生解码 / 内嵌预览` 与机型 / 镜头 / 光圈 / 快门 / ISO 摘要；DNG 应显示 `原生解码 4032×3024` 之类真实画幅；套用一个 LUT 并导出 JPG，在相册查看导出图的 EXIF 是否带拍摄参数且分辨率等于原图；通过「导入 RAW」选一个 JPG 或 `.cube` 应提示「请选择 RAW 文件」。
26. 无损链路：选一张 JPG，**不做任何调整**直接导出 JPG / 选「保留 EXIF」→ 提示「未做编辑，原图无损复制，未重新压缩」，导出文件字节数应与原图一致（或极接近，视 MediaStore 命名）；同一张图切到 PNG 导出则是重新编码的 PNG；随便拉一下曝光再导出 JPG → 按原图分辨率重新渲染。对一张 12MP DNG 不做调整导出 JPG → 提示无损复制不适用于 RAW，会原生解码按原分辨率导出；若设备内存不足会提示「内存不足，已降采样保存」。

## 9. 代码结构

```
core/
├── ImageProcessManager.kt       // 门面：加载 / 导入 LUT / 渲染 / 导出（含线程切换、分条处理、无损复制、OOM 兜底）
├── GeometryTransformer.kt       // 裁剪 / 拉直 / 透视 / 旋转 / 翻转位图（预览与导出共用）
├── ExifInfo.kt / ExifReader.kt  // EXIF 数据类与读取（含从内存字节读取内嵌预览 EXIF）
├── BitmapLoader.kt              // 采样解码（防 OOM）+ 按 EXIF 方向旋正
├── raw/
│   ├── RawContainer.kt          // 纯 Kotlin：RAW 类型识别 / TIFF IFD / CR3 CMT / JPEG 预览扫描与提取
│   ├── DngDecoder.kt            // 纯 Kotlin：DNG 原生解码（IFD/SubIFD、CFA/LinearRaw、去马赛克、色彩矩阵、降采样预览）
│   ├── LosslessJpegDecoder.kt   // 纯 Kotlin：SOF3 无损 JPEG 解码（单分量 CFA / 3 分量 LinearRaw，2..16bit）
│   ├── RawLoader.kt             // Android 层：缓存临时文件 mmap → DNG 原生解码 / 预览 → 合并 EXIF → 旋正
│   └── RawInfo.kt               // 界面展示用 RAW 摘要（含原生解码标记）
├── lut/                         // CubeLut / CubeLutParser / LutProcessor / BuiltInLuts（清单由脚本生成）
├── adjust/
│   ├── ToneLutBuilder.kt        // 白平衡/曝光/影调/对比度/亮度/曲线 → 三通道 4097 级浮点表（附整数版兼容）
│   ├── FloatColorPipeline.kt    // 浮点调色主管线：LUT → 色调表 → 颜色 → 漏光 → 颗粒 → 暗角 → 蒙版 → 单次量化 + 抖动
│   ├── CurveMath.kt             // 单调三次 Hermite 插值 + 查表采样
│   ├── ColorOps.kt              // 自然饱和度/饱和度/8 色系 HSL/色彩分级（整数版 + applyFloat 浮点版）
│   ├── GrainEffect.kt           // 确定性胶片颗粒
│   ├── WhiteBalancePicker.kt    // 白平衡吸管 → 色温/色调参数反推
│   ├── MaskMath.kt              // 局部蒙版权重（渐变 / 椭圆 / 笔触，纯函数）
│   ├── LocalMaskApplier.kt      // 局部蒙版按权重应用（整数版 + prepareFloat/applyFloat 浮点版）
│   ├── SpatialEffects.kt        // 锐化 / 清晰度 / 去雾 / 降噪 / 辉光 / 柔焦 / 色差
│   ├── HealProcessor.kt         // 修复笔：局部克隆 + 羽化
│   ├── ColorMatcher.kt          // 参考图追色：统计 → 参数
│   └── ColorGrader.kt           // 旧版整数调色总管（保留兼容与单测对照）
├── image/
│   └── Histogram.kt             // RGB + 亮度 256 级直方图
├── watermark/                   // WatermarkConfig / ExifWatermarkFormatter / WatermarkRenderer / FrameRenderer（留白画框）
├── export/ImageExporter.kt      // 编码 → 可选写 EXIF → 插入 MediaStore；原图字节级无损复制
├── ai/GeminiRetoucher.kt        // Gemini 看画面 → 只回 JSON 参数 → 本机套用
└── params/
    ├── EditParams.kt            // Adjustments + EditParams（全部可序列化）
    ├── ToneCurve.kt             // 四点曲线模型 + 控制点整理（最多 8 点）
    ├── HslAdjustments.kt        // 8 色系混色模型
    ├── ColorGrading.kt          // 色彩分级模型
    ├── Geometry.kt              // 裁剪框 / 拉直 / 透视 / 旋转 / 翻转模型
    ├── AdvancedParams.kt        // 细节 / 胶片 / 画框 / 局部蒙版 / 修复点模型
    ├── Recipes.kt               // 14 个内置风格配方
    ├── PresetStore.kt           // JSON 序列化（兼容 v1 预设）
    └── PresetPackage.kt         // zip 分享包 + 快照存储 + 草稿存储
ui/
├── MainScreen.kt                // 顶部操作 + 预览 + 工具分页 + 各对话框
├── EditorViewModel.kt           // 状态、撤销重做、防抖渲染、吸管、直方图、批量导出、预设、AI
├── EditorUiState.kt             // UI 状态 + 工具分页枚举
├── sections/                    // 每个工具分页一个文件：Presets/Light/Curve/Color/Hsl/Grading/Local/Detail/Effects/Film/Frame/Geometry/Heal/Lut/Watermark
├── components/
│   ├── CompareView.kt           // 分屏 / 长按原图 / 吸管取点 / 直方图叠加
│   ├── CurveEditor.kt           // 可交互曲线编辑器
│   ├── HistogramView.kt         // RGB 直方图绘制
│   ├── LutGallery.kt            // 内置 LUT 画廊（分类筛选 + 网格缩略图）
│   └── Controls.kt              // 卡片 / 滑块 / 标签组 / 颜色块
└── theme/Theme.kt
```

tools/
├── generate_luts.py             // 生成内置 LUT (.cube) 与 BuiltInLuts.kt，--check 可校验是否最新
└── make_test_dng.py             // 生成 DNG 单测夹具（CFA 未压缩 / 无损 JPEG / LinearRaw 3 通道无损 JPEG），仅用标准库

## 10. 性能与内存约定

- 预览图长边限制 **1440px**（`ImageProcessManager.PREVIEW_MAX_SIZE`），滑块实时可接受；参数变化经 100ms 防抖后只渲染最新一次。
- 导出默认按**原图分辨率**处理（不再设 8000px 硬上限）；仅全尺寸解码抛出 `OutOfMemoryError` 时退到长边 2048 重新解码并提示用户。按横条处理（约 200 万像素一条），浮点调色阶段每条缓冲约 3×200 万×4B ≈ 24MB（R/G/B 三个 FloatArray）外加约 8MB 像素条，按条释放，不做逐阶段整图拷贝。
- 浮点模式无调整时 `FloatColorPipeline.prepare` 返回 null，像素原样保留；空间滤波 / 水印 / 画框仍在 8bit 位图上进行。
- 无编辑且原图与导出格式同为 JPG / PNG、勾选保留 EXIF 时，`ImageExporter.copyOriginal` 直接把源文件字节流复制进 MediaStore，不做解码与重编码。
- 预览直方图按步长采样（最多统计约 16 万个像素）；几何变换后的底图在 ViewModel 缓存，滑动滑块时不会重复旋转 / 翻转。
- LUT 解析结果按路径缓存（`ConcurrentHashMap`），不会每次渲染都重新读文件。
- 所有耗时操作在 `Dispatchers.IO` / `Dispatchers.Default`。
- 撤销栈最多 60 步参数快照；450ms 内的连续参数变化合并成一步，避免拖动滑块刷爆内存。
- RAW 加载会把原文件复制到临时目录再 mmap，解析完成即删；非 DNG 容器扫描按 256KB 分块做字节匹配，25MB 文件在桌面 JVM 约 30ms，手机端为数百毫秒级。DNG 原生解码在桌面 JVM 上 12MP 约 0.3–0.9s（CFA 未压缩最快，3 通道 LinearRaw 无损 JPEG 最慢），预览因降采样与全尺寸耗时接近（仍要解完母像素）。

## 11. 水印模板占位符

`{model}` `{make}` `{lens}` `{aperture}` `{shutter}` `{iso}` `{focal}` `{date}`

规则：用 `|` 分段；某段里的占位符**全部**取不到值时整段丢弃；未知占位符原样保留以便发现拼写错误。
字号与边距按图片短边百分比换算，预览与全尺寸导出视觉一致。

## 12. 单元测试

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
| `GeometryTest` | 裁剪合法性 / 夹取、按比例调整裁剪框保持像素比、几何归一化与恒等判断 |
| `MaskMathTest` | 渐变方向与角度、径向与反向、画笔笔触与最大值合成 |
| `LocalMaskApplierTest` | 无效蒙版跳过、局部生效 / 外部不变、分条全局坐标、饱和度蒙版、重叠顺序 |
| `HealProcessorTest` | 克隆替换、半径外不动、零强度、羽化过渡、多个修复点 |
| `SpatialEffectsTest` | 中性返回 null、均匀画面不变、锐化 / 降噪 / 清晰度 / 去雾 / 辉光 / 柔焦 / 色差、单行单列边界 |
| `ColorMatcherTest` | 统计均值 / 饱和度 / 透明像素跳过、明暗 / 暖冷 / 反差 / 饱和度建议方向、范围夹取 |
| `FrameRendererTest` | 画框版面尺寸、底部留白、关闭与极端百分比夹取 |
| `PresetPackageTest` | zip 打包 / 解包（含 LUT）、文件名清理、非法包报错、快照与草稿编解码 |
| `BuiltInLutsTest` | 清单 id / 资源名唯一、分类合法、29 个 `.cube` 均可解析且输出落在 0..1、黑白模板近似灰阶、每个风格都确实改变了颜色 |
| `RawContainerTest` | 后缀 / MIME / 魔数识别、小端与大端 TIFF 元数据、DNG DefaultCropSize / CFA 画幅回退、CR3 的 CMT1/CMT2 解析、内嵌 JPEG 最大候选挑选、EXIF 内嵌缩略图跳过、无损 / 截断 JPEG 拒绝、跨 256KB 分块扫描、越界保护、原生解码摘要文案 |
| `DngDecoderTest` | CFA 未压缩全分辨率、无损 JPEG predictor 1/4 与未压缩逐像素一致、去马赛克后与解析式场景比对、CFA 预览降采样、LinearRaw 3 通道 + 线性化表 + SubIFD + Tile 多分量无损 JPEG（三张不同 Huffman 表）+ 预览降采样、非法 / 截断 / 空 IFD 返回 null |
| `FloatColorPipelineTest` | 中性参数返回 null、与旧整数管线误差范围（最大 ≤10、平均 <1）、分条与整图逐像素一致、alpha 保留、平坦灰区抖动后量化级差 ≤2 |
| `EditParamsIdentityTest` | 默认参数为 identity；调色 / 曲线 / HSL / 分级 / 细节 / 胶片 / 蒙版 / 几何 / 画框 / 水印 / 修复各类改动均判定为非 identity；边界（LUT 强度 0、空文字水印、无笔触画笔）仍为 identity |

当前共 **177** 个 JVM 单元测试。DNG 夹具由 `python3 tools/make_test_dng.py app/src/test/resources/raw` 生成（仅标准库，已用 dcraw 交叉验证）。

## 13. 边界与已知限制

- 普通图片支持 JPG / PNG（WebP / HEIF 等能被系统解码的格式顺带可用，但未逐一测试）；RAW 支持见第 7 节：**DNG 原生解码**（2×2 CFA / 3 通道 LinearRaw、未压缩 / 无损 JPEG、8–16bit、Strip / Tile、LinearizationTable、DNG 规范色彩解算），其余 RAW 走内嵌 JPEG 预览。
- DNG 不支持的分支会回退内嵌预览：非 2×2 CFA（如 4 通道、X-Trans）、浮点 / 其它压缩（JPEG XL、有损）、LinearRaw 非 3 通道等；这类 DNG 若又没有内嵌预览则会报无法解析。
- 其它 RAW（ARW / CR2 / CR3 / NEF / RAF / ORF / RW2 等）的导出分辨率仍受内嵌预览限制（如部分 ARW 只有 1616×1080）；RAW 的镜头字段依赖容器 / 预览 EXIF，部分机型写在厂商 MakerNote 里读不到。
- 无损链路边界：浮点高精度只覆盖调色阶段（LUT / 色调 / 颜色 / 漏光 / 颗粒 / 暗角 / 局部蒙版 / 单次量化 + 抖动）；空间滤波（锐化 / 清晰度 / 去雾 / 降噪 / 辉光 / 柔焦 / 色差）、修复笔、水印、画框仍在 8bit 位图上处理。JPEG 导出本身是有损格式（质量 100 也经 DCT 量化），要完全无损请导出 PNG；无编辑同格式导出 JPG / PNG 时才走原文件字节复制（RAW 不适用，且未勾选保留 EXIF 时会重新编码以去掉 EXIF）。
- 全尺寸导出若真的 OOM 会降级到长边 2048 并在提示里标明「已降采样保存」；若降级后仍失败会报错，不会静默输出低分辨率成片。
- RAW 导入只能单张选择（系统 Photo Picker 不列出 RAW，所以不做多选批量）；草稿里的 RAW Uri 依赖系统授予的持久读权限，文件被移动 / 清理后草稿恢复会失败。
- 不做相机 Wi-Fi、PTP、蓝牙、FTP、图库管理。
- 导出 PNG 时不写 EXIF（Android 平台对 PNG EXIF 支持有限）。
- 曲线 / 混色 / 分级为 CPU 逐像素实现，24MP 原图导出会慢至数秒级；预览因 1440px + 防抖仍然实时。
- 批量导出逐张顺序处理，取消在下一张开始前生效（当前张会处理完）。
- AI 修图需要自备 Gemini API Key（存本机 SharedPreferences），需要网络；Key 不随预设导出。
- 预设里的 LUT 是私有目录的绝对路径，跨设备导入预设时如果对端没有同名 LUT，该 LUT 会被忽略，其余参数照常生效；使用 zip 分享包可把 LUT 一起带走。
- 参考图追色只反推曝光 / 对比 / 色温 / 色调 / 饱和度五项全局参数，不做像素级色彩迁移，也不改变 HSL 与分级。
- 修复笔为本地克隆修复（取样→羽化覆盖），不做 AI 内容生成 / 消除；修复点坐标基于源图，若先旋转 / 裁剪再点，位置按当前画面计算，建议先修复再裁剪。
- 局部画笔是点按叠加圆形笔触（可撤销最后一笔 / 清空），不支持连续涂抹轨迹。
- 画框会扩大导出画布尺寸；PNG 导出不写 EXIF 偏移信息。
- 内置 LUT 由脚本生成；`BuiltInLuts.VERSION` 升级后首次启动会覆盖私有目录里的同名内置 `.cube`（若你恰好导入了同名文件，也会被内置版本替换）。
- 内置 LUT 的 17³ 网格对肤色与高光过渡做了平滑处理，但极端色（如高饱和霓虹灯）会因色域映射而略有去饱和，这是为了避免偏色与色带。
