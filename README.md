# LUTdemo · 安卓图像管线模块

一个**独立**的 Android 图像处理 App：图片导入 → EXIF 读取 → CUBE 3D LUT → 专业调色（光效 / 曲线 / 混色 / 分级 / 质感）→ 文字 / logo 水印 → 对比预览 → 导出 JPG / PNG / 16bit TIFF。

同时提供一整套移动端修图工作流：**风格配方**（一键完整风格 + **配方强度**）、**参考图追色**、**局部蒙版**（线性渐变 / 径向 / 画笔，**密度 / 擦除 / 硬度 / 流量 / 局部模糊 / 马赛克**）、**细节**（锐化 / 清晰度 / **纹理** / 去雾 / 降噪）、**胶片氛围**（辉光 / 漏光 / 柔焦 / 色差）、**双重曝光 / 纹理叠加**、**裁剪 / 拉直（含自动拉直）/ 透视矫正 / 镜头校正（畸变 / 暗角补偿 / 色散）**、**修复笔**、**留白画框 + EXIF 文字**、**logo 图片水印**、**命名快照**、**草稿自动保存**、**最近编辑**、**复制 / 粘贴调色参数**、**预设 / 分享包 zip / Lightroom .xmp 导入导出**、**当前调色导出 .cube**、**白平衡吸管**、**自动校色**、**RGB 直方图**、**撤销 / 重做**、**长按看原图**、**批量套用 / 导出（含 RAW 多选）**、**批量 AI 修图（每张独立分析、可只离线、可多候选，含 RAW 多选）**、**非破坏性编辑步骤与可重放工程**、**前台服务批量导出**（通知栏进度 / 离开页面继续）、**颜色 / 亮度范围蒙版与布尔组合**、**规则化自动化**、**端侧 TFLite 智能蒙版**、**波形图 / 矢量示波器 / 斑马纹**、**GPU 预览加速**、**ICC / XMP-IPTC 元数据**、**深色 / 浅色 / 跟随系统主题**、**专业滑块（点数值精确输入 / 一键归零 / 双击标签复位）**、**调整概览（列出全部改动 + 一键重置）**、**前后对比拼图导出**、**AI 2.0**（自动修图 / 自然语言指令 / 三套风格候选 / 参数点评 / 主体感知蒙版 / 构图建议 / 离线顾问 / 方案强度 / 历史重放，国内智谱 / 通义 / Kimi / 硅基流动 / 豆包 / DeepSeek 一键接入 + 本地 Ollama + Gemini 免费 Key + 任意 OpenAI 兼容端点，纯文本模型自动只发统计摘要）、**RAW 导入**（DNG / ARW / CR2 / CR3 / NEF / RAF / ORF / RW2 等，**16bit 解码 + 机内白平衡色温显示**）、**崩溃日志**。

当前版本**不包含**相机通信、联机拍摄、视频 LUT、云端同步、Ultra HDR（后续可接索尼 A7C 无线传输的 JPG）。

---

## 1. 功能地图

| 工具分页 | 功能 | 参考同类 App |
| --- | --- | --- |
| 预设 | 14 个内置风格配方（LUT + 光效 + 曲线 + 分级 + 颗粒 的完整组合）+ **配方强度滑块**（0% 回到套用前）；**参考图追色**；**命名快照**（套用 / 批量套用 / 删除）；**复制 / 粘贴调色参数**（跨图片同步设置）；**最近编辑**（一键带参重开）；当前参数保存 / 载入；预设 JSON、**zip 分享包**（含 LUT）、**Lightroom .xmp 预设导入**（曝光 / 影调 / 白平衡 / HSL / 分级 / 曲线 / 纹理 / 颗粒等） | Lightroom 预设 / 同步设置 / 历史、VSCO 滤镜、像素蛋糕追色 |
| 光效 | **自动校色**（直方图统计：中位亮度定曝光、0.5%/99.5% 分位定黑白场、中间调灰世界定白平衡，可撤销可微调）；曝光（±2 EV）、对比度、高光、阴影、白色色阶、黑色色阶、亮度 | Lightroom 自动 /「光线」、Snapseed 自动调整 |
| 曲线 | RGB 总曲线 + 独立红 / 绿 / 蓝通道，最多 8 个控制点，单调三次 Hermite 插值，可拖动、点空白加点、背景带亮度直方图 | Lightroom「色调曲线」 |
| 颜色 | 色温、色调、自然饱和度、饱和度；**白平衡吸管**（点画面中性灰自动反推色温 / 色调） | Lightroom「颜色 / 白平衡」 |
| 混色 | 8 个色系（红橙黄绿青蓝紫洋红）× 色相 / 饱和度 / 明度 | Lightroom「颜色混合」、Snapseed 4.0 HSL |
| 分级 | 阴影 / 中间调 / 高光分别着色（色相 + 饱和度）与平衡 | Lightroom「色彩分级」 |
| 局部 | **线性渐变 / 径向（椭圆，可反向）/ 画笔** 三种蒙版；**蒙版密度**（整体强度）、画笔**硬度 / 流量 / 擦除模式**、**局部模糊（移轴 / 背景虚化）/ 局部马赛克（隐私打码）**；每个蒙版独立设置曝光、对比度、色温、色调、饱和度、自然饱和度；可在预览上点按取点 / 叠加笔触 | Lightroom 蒙版、Snapseed 局部 / 镜头模糊 |
| 细节 | 锐化（USM）、清晰度（中灰加权局部对比度）、**纹理（高频细纹反差，与清晰度分离）**、去雾（暗通道近似，负值加雾）、降噪（边缘保持 3×3） | Lightroom 纹理 / 清晰度、Snapseed 细节与结构 |
| 效果 | 颗粒强度 / 颗粒大小、暗角；**双重曝光 / 纹理叠加**（叠加任意图片，正片叠底 / 滤色 / 柔光 / 叠加 / 变亮 / 变暗混合 + 不透明度） | VSCO 颗粒、Lightroom「效果」、Snapseed 双重曝光 |
| 胶片 | 辉光（高光溢出）、漏光、柔焦、色差（径向 RGB 偏移） | Lightroom Glow、VSCO 胶片氛围 |
| 画框 | 留白画框（白 / 米 / 黑 / 棕，宽度可调）+ 底部 EXIF 参数文字（模板、字号、颜色、留白高度） | 拍立得边框、作品集留白 |
| 裁剪 | 交互式裁剪框（拖四角 / 整体移动 / 三分线 / 比例 1:1、4:5、3:2、16:9、原图）、拉直 -45°..45°（自动放大不露黑角）+ **自动拉直**（Sobel 边缘方向直方图估计倾角，带置信度）、水平 / 垂直透视矫正、旋转 90°、水平 / 垂直翻转；**镜头校正**（桶形 / 枕形畸变、暗角补偿、色散去紫边，纯径向模型 + 双线性重采样） | Snapseed 透视 / 自动、Lightroom 裁剪 / 几何 / 光学 |
| 修复 | 本地克隆修复笔：点按污点自动从 2.6 倍半径外取样并羽化覆盖，可撤销 / 清空 | Snapseed 修复、Lightroom 移除（本地版） |
| LUT | **29 个内置风格**（胶片 / 电影 / 日系 / 氛围 / 黑白 五类，分类筛选 + 当前照片缩略图）、**搜索 / 星标收藏 / 最近使用排序**、LUT 强度、导入 .cube、**把当前调色导出为 33³ .cube**（可进剪映 / 达芬奇 / PS 复用） | 3D LUT 工具、VSCO 滤镜、3D LUT Creator |
| 水印 | 自定义文字 / EXIF 模板，颜色、透明度、字号、边距、位置；**logo 图片水印**（独立位置 / 大小 / 不透明度，PNG 透明底，按短边百分比缩放） | Snapseed 文字、Dazz 日期水印、摄影师署名 logo |
| AI | **自动修图 / 自然语言指令修图 / 三套风格候选 / 当前参数点评**；模型只回参数 JSON（全局 14 项 + 曲线 + 8 色混色 + 色彩分级 + 细节 + 胶片 + LUT + 拉直 / 裁剪 + 主体框局部调整），本机全分辨率浮点管线出图；**快捷指令 chips**、**方案强度**（0% 回到套用前）、**历史重放**（最近 12 套）、**60 秒结果缓存**、**离线统计顾问兜底**、**批量 AI 修图**（每张图独立分析并单独出片：相册 / SAF 多选、任务与指令复用、统一强度、仅离线、多候选各导出一份、逐张进度与失败隔离）；**国内服务一键预设**（智谱 glm-4v-flash 免费视觉 / 通义 qwen-vl-max / Kimi / 硅基流动 / 豆包方舟 / DeepSeek 纯文本 / 本地 Ollama，点选自动填端点与模型并给出 Key 申请提示），也支持 Gemini 免费 Key 与任意 OpenAI 兼容端点（LM Studio / 自建网关），模型自动回退；**纯文本模式**（deepseek-chat 等不支持图片的模型自动不传图、只发画面统计摘要）；**端侧 TFLite 智能蒙版**（人物模型 NNAPI + 天空 / 主体启发式分割）、**场景增强**、**后台服务与规则自动化** | Lightroom AI 自动 / 智能蒙版 / 批量同步、Snapseed 智能调整、各类「一句话修图」 |
| 导入 RAW | 支持 **DNG / ARW / CR2 / CR3 / NEF(NRW) / RAF / ORF / RW2 / PEF / SRW** 等常见 RAW；**LibRaw 原生解拜耳到传感器全分辨率**——索尼全系 ARW（未压缩 / ARW2 12bit 压缩 / ARQ 无损压缩 / Compression 6 无损 JPEG / 压缩类型 32766 的 ARW6）以及 DNG、CR2/CR3、NEF、RAF、ORF、RW2 等；自研纯 Kotlin DNG 解码器作为 DNG 兜底，都失败时才回退内嵌最高分辨率 JPEG 预览 | Lightroom 移动版 RAW 导入 |

预览与导出：

- **分屏对比 / 原图 / 效果** 三种模式，分屏可拖动分割线
- **长按预览看原图**，松手恢复（Lightroom / Snapseed 手势）
- **RGB 直方图** 叠加在预览右上角（可开关），曲线编辑器背景也显示亮度直方图
- **撤销 / 重做**（最多 60 步，滑块连续拖动 / 拖曲线按 450ms 合并成一步）
- **导出**：JPG（质量 0–100，默认 100，**libjpeg-turbo 4:4:4 色度不降采样**，可切回系统编码）/ PNG / **16bit TIFF**（仅颜色类参数时浮点管线直出 16bit，不经过 8bit 量化）；**长边缩放**（原尺寸 / 2048 / 4096）、**文件命名模板**（{name} {date} {time} {make} {model} {width} {height} {iso} {aperture} {shutter} {seq} 等）、**相册子目录自定义**、保留 EXIF 开关、**GPS 默认剥离**；**未做任何编辑且导出格式与原图一致时直接无损复制原文件字节**（不重新压缩）；有编辑时按原图分辨率渲染，仅内存不足时兜底降采样并提示
- **前后对比拼图导出**：原图 + 效果图横向 / 纵向拼接（带标签），直接保存到相册
- **批量导出**：相册多选 / **SAF 多选（支持 RAW）** → 每张套用当前参数导出，逐张读取 EXIF，页面顶部显示进度，可取消；快照列表里「批量」可直接把某个快照套到多张图
- **批量 AI 修图**：「AI 批量」→ 选任务（自动 / 指令 / 风格候选）、指令、方案强度、仅离线、每套候选各导出一份、基线（中性或当前参数）、RAW 多选开关 → 导出设置 → 系统多选；每张图各自分析、各自生成参数、各自全分辨率导出，逐张 EXIF、进度 / 模型 / 离线次数、可取消、单张失败不打断整批
- **RAW 导入**：顶部「导入 RAW」通过系统文件选择器选 RAW 文件；预览下方显示 `RAW · 类型 · 画幅 · 原生解码 / 内嵌预览` 与拍摄参数摘要；导出 JPEG 时用解析到的拍摄参数补齐 EXIF
- **草稿自动保存**：参数 / 图片变化 800ms 后自动写入 `files/draft.json`，下次启动询问是否恢复
- **工作流与专业工具**（v3.0）：编辑步骤历史可跳到任意一步、工程文件导入导出（JSON，可重放）；批量 / AI 批量由**前台服务**执行，离开页面继续并在通知栏显示进度与取消；**波形图 / 矢量示波器 / 斑马纹**与过曝欠曝比例；**颜色 / 亮度范围蒙版**和叠加 / 减去 / 相交的布尔组合；**规则化自动化**（按 ISO / 机型 / 亮度 / 场景等条件自动套配方，可导入导出规则）；**端侧 TFLite 分割蒙版**（内置 244KB 人物模型，天空 / 主体 / 背景用启发式，全部离线）；**场景增强**给出 2–3 套分区方案；**GPU 预览加速**（OpenGL ES 2.0 基础调色，失败自动回退 CPU）；**ICC 嵌入 / XMP-IPTC 版权**与中英双语资源、折叠屏预览高度自适应
- **细节与可用性打磨**（v3.1）：**深色主题**（跟随系统 / 强制浅 / 强制深，本机持久化，修图更护眼）；**专业滑块**——点右侧数值弹精确输入框、偏离默认出现「↺」一键归零、双击标签复位（光效 / 颜色 / 细节面板已接入）；**调整概览**——预览下一行显示「已改 N 项」，点开按分组列出所有偏离默认的改动并可一键全部重置；空态可直接点击选图、关键控件补齐无障碍语义
- **AI 2.0**：在「服务设置」一键选国内服务（首推智谱 glm-4v-flash，完全免费、支持图片、国内直连；也可通义 / Kimi / 硅基流动 / 豆包 / DeepSeek / 本地 Ollama / Gemini），只需补自己的 Key；模型看 1024px 压缩预览只回参数 JSON（DeepSeek 等纯文本模型自动改为只发统计摘要、不传图）；自动修图 / 指令修图 / 三套风格候选 / 参数点评四种任务；方案可预览、可应用、可调强度、可撤销、可存历史重放；未配 Key 或云端失败自动降级为完全离线的本地统计顾问。AI 不生成像素、不替换图片，成片画质与 RAW / 16bit 链路不变；「AI 批量」把这条链路扩展到多张图，每张单独分析而不是共用一套参数

## 2. 环境要求

| 项目 | 版本 |
| --- | --- |
| Android 最低版本 | API 29（Android 10） |
| compileSdk / targetSdk | 34 |
| Kotlin | 2.0.21 |
| AGP | 8.5.2 |
| Gradle | 8.7（仓库已带 wrapper） |
| JDK | 17 |
| NDK | 26.3.11579264（r26d，编译 LibRaw 原生库） |
| CMake | 3.22.1（Android SDK 自带版本） |

依赖只有 Compose（BOM 2024.09.03）、`androidx.exifinterface`、`kotlinx-serialization-json`。
调色 / 修图 / 导出 / 自研 DNG 解码全部是自研实现；唯一的原生组件是 RAW 解码用的 **LibRaw 0.23.0**（源码随仓库放在 `app/src/main/cpp/libraw/`，LGPL 2.1 / CDDL 双许可），编译成 `liblutraw.so` 通过 JNI 调用，不依赖任何第三方图像处理 SDK 或预编译二进制。

## 3. 构建与运行

1. 首次构建需要 NDK 26.3.11579264 与 CMake 3.22.1（Android Studio 会按提示安装，命令行可执行）：
   ```bash
   sdkmanager "ndk;26.3.11579264" "cmake;3.22.1"
   ```
   然后打开本目录或用命令行构建（会自动编译 `app/src/main/cpp` 里的 LibRaw + JNI 并打进三个 ABI）：
   ```bash
   ./gradlew :app:assembleDebug
   ./gradlew :app:testDebugUnitTest   # 纯 JVM 单元测试，不需要模拟器
   ```
2. 运行 `app` 到 Android 10 及以上的设备 / 模拟器。
3. 应用**不需要任何危险权限**：选图走系统 Photo Picker / SAF，导出走 MediaStore 写入自己创建的条目。
   唯一权限是 `INTERNET`，仅用于可选的 AI 修图（不配 Key 时全程离线，不需要联网）。

## 4. 调色管线

处理顺序（与 Lightroom 的调整顺序基本一致）：

```
解码 + EXIF 旋正（RAW：LibRaw 原生解码到传感器全分辨率；DNG 仍有自研兜底；都失败才用内嵌 JPEG 预览）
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
  - **导入**：RAW（索尼 ARW 全系列、DNG、CR2/CR3、NEF、RAF、ORF、RW2 等）由 LibRaw 直接解传感器原始数据并去马赛克到**传感器全分辨率**（预览走半尺寸加速）；DNG 还有自研 `DngDecoder` 兜底；JPG / PNG 等按原图分辨率解码，不做 `inSampleSize` 采样；预览才限 1440px。
  - **调色**：色调表（`ToneLutBuilder.buildFloat`，4097 级浮点表）、LUT 三线性插值、ColorOps（饱和度 / HSL / 分级）、漏光 / 颗粒 / 暗角 / 局部蒙版全部在 `FloatArray`（0..1）上计算（`FloatColorPipeline`），中间不落 8bit；整段流程只在最后量化一次，并叠加 8×8 Bayer 有序抖动避免渐变断层。
  - **导出**：未做任何编辑（`EditParams.isIdentity`）且原图是 JPG / PNG、导出格式一致、勾选保留 EXIF 时，直接把原文件字节复制到相册（保留原文件名以外的全部字节，含 EXIF / ICC），结果标记 `losslessCopy`；有编辑或 RAW 时按原分辨率加载并渲染：RAW 由 LibRaw 全尺寸解码，全尺寸失败（通常为内存不足）自动退回半尺寸并提示「已降采样保存」；普通图片只有全尺寸解码真的抛出 `OutOfMemoryError` 才退到长边 2048 重新解码并提示。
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
- **RAW 解析**：Android 端由 `NativeRaw` 通过 JNI 调内置的 **LibRaw 0.23.0**（`app/src/main/cpp/libraw/`，`-O2` 编译成 `liblutraw.so`，仅 `-O2`/`-w`，覆盖 arm64-v8a / armeabi-v7a / x86_64）做完整原生解码：`open_file` → `unpack`（按索尼 ARW1/ARW2/ARQ/Compression 6/32766 ARW6 等各自解码器）→ `dcraw_process`（AHD 去马赛克、相机白平衡、色彩矩阵、sRGB gamma）→ 8bit RGB 直写 ARGB_8888 Bitmap（`AndroidBitmap_lockPixels` 零拷贝，不经过 Java 堆）；随后释放 LibRaw 内部缓冲。DNG 的纯 Kotlin 兜底路径（`DngDecoder` + `LosslessJpegDecoder`）支持 CFA 拜耳与 3 通道 LinearRaw、未压缩 8/16bit 与 SOF3 无损 JPEG、Strip / Tile、`LinearizationTable`、`BlackLevel` / `WhiteLevel`、`DefaultCropSize`、DNG 规范色彩解算与 Malvar-He-Cutler 去马赛克。元数据仍由 `RawContainer` 解析（TIFF 系走 IFD 树；CR3 解 ISO BMFF 的 `CMT1` / `CMT2`；RAF 由内嵌预览 EXIF 补齐）；最后兜底的内嵌预览按 JPEG 段结构扫描最大 8bit JPEG。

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

RAW 解码分三层，优先级从高到低：

1. **LibRaw 原生解码（JNI，主力）**：`app/src/main/cpp/` 内置 **LibRaw 0.23.0**（master 快照 `b2065d2`，裁剪后的源码约 2.4MB）编译为 `liblutraw.so`。直接解传感器原始数据 → AHD 去马赛克 → 相机白平衡 / 色彩矩阵 / sRGB → **16bit RGB** → 8×8 Bayer 抖动降位后写入 ARGB_8888 Bitmap（`AndroidBitmap_lockPixels` 零拷贝；16bit 中间结果避免在解码端直接截断出色带）。覆盖：
   - **索尼 ARW 全系列**：未压缩 14bit、ARW2 8/12bit 压缩（Compression 32767）、ARQ 无损压缩、Compression 6 无损 JPEG、2025 年起的 Compression 32766 轻量压缩（ARW6，`sony_arw6_load_raw`）
   - **DNG**（含 iPhone ProRAW、Lightroom 转出的线性 DNG）、**佳能 CR2 / CR3**、**尼康 NEF / NRW**、**富士 RAF**、**奥林巴斯 / OM SYSTEM ORF**、**松下 RW2**、**宾得 PEF**、**三星 SRW** 等 LibRaw 支持的格式
2. **自研纯 Kotlin DNG 解码器**（`DngDecoder` + `LosslessJpegDecoder`）：LibRaw 失败时兜底 DNG
3. **内嵌最高分辨率 JPEG 预览**：前两层都失败时的最后兜底（容器元数据始终由 `RawContainer` 解析）

**原生解码参数**：`use_camera_wb=1`（相机白平衡）、`output_color=1`（sRGB）、`output_bps=16`（16bit 中间精度 + 抖动降位）、`user_qual=3`（AHD 去马赛克）、`user_flip=-1`（按相机方向自动旋正）；原生解码同时回传 `cam_mul` 白平衡增益，换算成**机内白平衡色温（≈ xxxxK，McCamy 近似）显示在 RAW 信息栏**；预览传 `half_size=1`（长边约全尺寸一半，再按需缩到 1440px），导出按传感器全分辨率。`nativePrepare` 完成后立即释放 LibRaw 内部缓冲，只保留最终 RGB 图像，降低随后分配 Bitmap 的峰值内存。

**自研 DNG 兜底能力**（`DngDecoder` + `LosslessJpegDecoder`）

| 能力 | 说明 |
| --- | --- |
| 图像类型 | CFA 拜耳（Photometric=32803，2×2 常规 RGGB 类阵列）与 LinearRaw（Photometric=34892，3 通道线性 RGB）；主图在 IFD0 或 SubIFD 均可，SubIFD 自动继承 IFD0 上的 DNG 公共标签 |
| 采样 | Strip / Tile；未压缩 8/16bit；无损 JPEG（SOF3，Compression=7）单分量与 3 分量交织，按 SOS 的 Td 高半字节选 DC Huffman 表，支持 2..16bit 精度、predictor 1..7、restart interval、FF00 去填充 |
| 线性化 | `LinearizationTable`（把 8bit / 12bit 存储索引映射为线性值），之后按 `BlackLevel` / `WhiteLevel` 归一化 |
| 裁剪 / 电平 | `BlackLevel`（单值 / 3 通道 / 2×2 repeat 按 CFA 位置平均）、`WhiteLevel`、`DefaultCropOrigin` / `DefaultCropSize` |
| 色彩 | 按 DNG 规范第 6 章：`ColorMatrix1/2`、`CameraCalibration1/2`、`ForwardMatrix1/2` 按 CalibrationIlluminant 色温倒数插值；由 `AsShotNeutral` 迭代求白点或取 `AsShotWhiteXY`（缺省 D65）；`AnalogBalance`；Bradford 色适应到 D50；`BaselineExposure` 归一化进矩阵；最后转线性 sRGB → sRGB 编码（8×8 抖动） |
| 去马赛克 | Malvar-He-Cutler 5×5；非 RGGB 排列自动求偏移平移 |
| 方向 / 预览 | TIFF Orientation 1..8 由 `RawLoader` 旋正；预览按 2 的幂因子盒式降采样（CFA 块内按颜色分别平均，LinearRaw 块内逐通道平均），全尺寸导出不采样 |

**内嵌预览与元数据（兜底路径）**

| 系列 | 格式 | 元数据来源 | 预览来源 |
| --- | --- | --- | --- |
| 开放 / TIFF 系 | DNG、CR2、NEF / NRW、ARW、ORF、RW2、PEF、SRW 等 | TIFF IFD + Exif IFD（DNG 额外读 `DefaultCropSize`） | 整文件扫描最大内嵌 JPEG |
| 佳能 CR3 | CR3（ISO BMFF） | `moov` 内 `CMT1`（IFD0）与 `CMT2`（Exif IFD） | 整文件扫描最大内嵌 JPEG |
| 富士 RAF | RAF | 内嵌预览 JPEG 的 EXIF（没有时留空） | 整文件扫描最大内嵌 JPEG |

**工作方式**

1. 「导入 RAW」走 SAF 文件选择器（`*/*`，兼容各家文件管理器对 RAW MIME 的差异），文件先复制到应用缓存临时目录，解析完立即删除，不需要存储权限。
2. 元数据：机型、镜头、光圈、快门、ISO、焦距、拍摄时间、方向由 `RawContainer` 读取（TIFF IFD / CR3 CMT / RAF 内嵌 EXIF），与原生解码结果合并。
3. 预览：`NativeRaw.decode(halfSize=true)` 半尺寸原生解码 → 缩放到长边 1440px：Sony ARW 6000×4000 的预览来自 3012×2012 半尺寸，而不是 1616×1080 的机内预览；LibRaw 失败时 DNG 尝试自研解码，再失败才扫描内嵌 JPEG。原生解码的方向由 LibRaw 自动旋正，`RawInfo` 直接标记 `原生解码`。
4. 导出：`RawLoader.load(maxSize=null)` 让 LibRaw 按传感器全分辨率解码；全尺寸失败（通常为内存不足）自动退回半尺寸，`RawInfo.downscaled=true`，导出提示「内存不足，已降采样保存」。DNG 回退自研解码，最后才用内嵌预览。
5. 导出 JPEG 时，如果源图 EXIF 读不到（RAW 容器），就用解析出的拍摄参数补齐 `Make / Model / LensModel / FNumber / ExposureTime / ISO / FocalLength / DateTimeOriginal`（`ExifInterface` 对 `FNumber` / `ExposureTime` 要求十进制字符串，代码里专门做了小数格式化）。

**实测样本**（真实文件仅本地验证、不提交到仓库）

| 样本 | 结果 |
| --- | --- |
| Sony NEX-VG900 ARW（25MB，Compression 32767 / ARW2） | LibRaw 原生解码 **6024×4024**（桌面 JVM 全尺寸约 1.6s、半尺寸 3012×2012 约 0.25s）；机身内嵌预览只有 1616×1080，原生解码像素数是其约 14 倍，树叶与栅栏阴影细节完整保留，画面与机内预览 / dcraw 一致 |
| Canon EOS 400D CR2（9MB） | 原生解码 3906×2602，flip=3 自动旋正 |
| Nikon D3S NEF（11MB） | 原生解码 4284×2844 |
| iPhone 11 DNG（Lightroom 6.3.1 由 HEIC 转出，19MB） | LibRaw 与自研 `DngDecoder` 均可解：4032×3024（flip=6 后 3024×4032），色彩与 dcraw 参考一致 |
| Leica M8 DNG（10MB） | LibRaw 与自研 `DngDecoder` 均可解：3916×2634（自研路径按 DNG 规范做光源色适应），色彩与 dcraw 一致 |
| 合成夹具（`tools/make_test_dng.py`） | CFA 未压缩 / 无损 JPEG predictor 1/4；LinearRaw 3 通道 8bit + 线性化表 + Tile 3 分量无损 JPEG（三个分量各用不同的 Huffman 表）；均与 dcraw 交叉验证一致 |

**边界**

- LibRaw 是成熟的开源 RAW 解码库（dcraw 系），索尼各代 ARW 变体的解码器都在其中；但手头真实样本只覆盖 NEX-VG900 的 ARW2，其余 ARW 变体（ARQ / Compression 6 / 32766 ARW6）依赖 LibRaw 0.23.0 的实现，未逐一拿真机文件目检。
- LibRaw 无法解码的文件（极新机型、损坏 / 裁剪过的文件、部分特殊格式）会依次回退自研 DNG 解码 / 内嵌 JPEG 预览；连内嵌预览都没有时会提示「无法解析该 RAW 文件」。
- 原生解码输出为 LibRaw 处理后的 **16bit sRGB**，写位图时叠加 8×8 Bayer 抖动降到 8bit（避免渐变色带）；之后进入浮点调色管线只在末段再量化一次。它不等于「保留 16bit 线性传感器原始值」的摄影后期管线；**要真正的 16bit 成片请导出 16bit TIFF**（仅颜色类参数时浮点管线直接以 16bit 写出）；导出 JPEG 本身仍是有损编码（本应用默认 libjpeg-turbo 4:4:4 + 质量 100，已是 JPEG 上限），要数学无损请导出 PNG / TIFF。
- 预览是半尺寸解码后再缩放，导出是传感器全分辨率；24MP 以上全尺寸解码在内存较小的手机上可能触发半尺寸回退（并提示降采样）。
- Sigma X3F 若 LibRaw / 内嵌预览都读不出会提示无法解析。
- RAW 批量导出请走「批量导出」里的 SAF 多选（系统 Photo Picker 不会列出 RAW，但文件管理器可以）；参考图追色仍不支持直接选 RAW。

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
14. 「AI 修图」→「服务设置」切到「国内/兼容端点」，点「智谱GLM·免费」chip 自动填好端点与 glm-4v-flash，到 open.bigmodel.cn 申请 Key 填入保存；点「一键自动」分析并套用建议参数与 LUT（需要网络与可用 Key）；不填 Key 直接运行会使用离线顾问。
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
25. 「导入 RAW」→ 在系统文件选择器选一个索尼 `.arw`（以及 `.dng` / `.cr2` / `.cr3` / `.nef` / `.raf`）→ 预览区下方显示 `RAW · 类型 · 原生解码 W×H`（如 ARW 应为 6024×4024 等比原图尺寸，而不是 1616×1080 的内嵌预览尺寸；预览本身显示为 1440px 级别的位图）与机型 / 镜头 / 光圈 / 快门 / ISO 摘要；套用一个 LUT 并导出 JPG，在相册查看导出图的 EXIF 是否带拍摄参数、分辨率是否等于传感器全画幅（内存不足时提示「已降采样保存」）；通过「导入 RAW」选一个 JPG 或 `.cube` 应提示「请选择 RAW 文件」。
26. 无损链路：选一张 JPG，**不做任何调整**直接导出 JPG / 选「保留 EXIF」→ 提示「未做编辑，原图无损复制，未重新压缩」，导出文件字节数应与原图一致（或极接近，视 MediaStore 命名）；同一张图切到 PNG 导出则是重新编码的 PNG；随便拉一下曝光再导出 JPG → 按原图分辨率重新渲染。对一张 12MP DNG / ARW 不做调整导出 JPG → 提示无损复制不适用于 RAW，会原生解码按原分辨率导出；若设备内存不足会提示「内存不足，已降采样保存」。

27. 「光效」→ 点「自动校色」：对一张偏暗 / 偏色的照片，曝光 / 对比 / 黑白场 / 色温色调被自动改写且可「撤销」；纯色图点自动校色应提示变化很小或几乎不动对比。
28. 「裁剪」→ 点「自动拉直」拍一张歪的地平线：提示检测角度与置信度，拉直滑块被写入；「镜头校正」拉畸变看桶形收敛（不露黑角）、拉暗角补偿看四角提亮、拉色散看边缘紫边减少。
29. 「局部」→ 新建画笔蒙版，调「笔触硬度」「流量」，切「擦除模式」在已画区域点几笔应把提亮擦掉；拖「蒙版密度」看整体强度缩放；给一个径向蒙版加「局部模糊」看背景虚化（移轴），加「局部马赛克」看打码。
30. 「细节」→ 单独拉「纹理」±50，观察高频细纹反差与「清晰度」的中频对比确实不同。
31. 「效果」→「选择叠加图片」选一张纹理 / 星空 PNG，切换正片叠底 / 滤色 / 柔光等混合模式并调不透明度；「移除叠加」后画面恢复。
32. 「水印」→「选择 logo 图片」选一张透明底 PNG，调宽度 / 不透明度 / 位置；与文字水印同时出现且互不影响；「移除 logo」有效。
33. 「LUT」→ 输入关键词搜索风格、点缩略图右上角星标收藏、切「只看收藏」/「最近使用」/「收藏优先」排序；点「导出当前调色为 .cube」写出 33³ LUT 文件，导入其它软件可复用同一风格。
34. 「预设」→ 套用配方后拖「配方强度」从 100% 到 0%（回到套用前）；「复制当前调色」→ 换一张图 →「粘贴到当前图」，构图 / 水印 / 蒙版不受影响；「最近编辑」里点「重新打开」应带回当时的参数；「导入 Lightroom .xmp 预设」选一个 LR 预设，光效 / 曲线 / HSL / 分级被映射过来。
35. 「导出」→ 选「TIFF（无损 16bit）」导出，用支持 16bit 的软件打开确认每通道 16bit；只调光效时提示「浮点管线直出」，加了锐化 / 水印后仍导出 16bit TIFF（8bit 成品扩位）。改「长边」「文件命名模板」「相册子目录」「保留 EXIF」「GPS」「4:4:4」逐项验证文件名、尺寸、目录与画质；关掉 4:4:4 时红色边缘略糊。
36. 「批量导出」→ 用文件选择器多选（含多个 RAW）套用同一参数导出，逐张 EXIF 正确、顶部有进度；「导出前后对比拼图」选横向 / 纵向，相册里应出现带「原图 / 效果」标签的拼图。
37. 「AI」→ 切到「指令修图」点快捷 chip「日系清新」，参数自动套用且可撤销；「风格候选」一次给出 3 套卡片，逐张点「应用」比较；「参数点评」只给文字不改参数；应用后拖「AI 效果强度」到 0% 回到套用前、拉回 100% 恢复；「历史建议」点「重放」重新套用；同一请求 60 秒内重复运行应提示复用缓存；在「服务设置」里点「本地Ollama」预设填局域网地址后同样可用；点「DeepSeek」预设应自动关闭「模型支持图片输入」开关（纯文本模式，不传图只发统计摘要）；断网或填错 Key 时自动降级离线顾问并给出提示。
38. 「AI 批量」→ 任务选「自动修图」、强度 80%、导出 JPG → 相册多选 3 张明暗不同的照片，顶部显示 `AI 批量 x/y`、当前第几张、模型与离线次数，完成后提示处理 / 导出 / 失败数量，三张图的效果应各不相同；换「指令修图」填一句指令再跑一次；开「仅用离线顾问」后全程不联网也能完成；切「风格候选 + 每套各导出一份」，每张应产出最多 3 个带方案名后缀的文件；开「用文件选择器多选 RAW」选几个 ARW，导出图应为传感器全画幅且 EXIF 带拍摄参数；中途点「取消」应在当前张处理完后停止并给出已完成数量。

39. 「工作流」→ 调几次参数后步骤列表出现记录，点早期步骤应回到当时效果、再点后面的步骤可前进；「导出工程」写 JSON，「导入工程」恢复全部步骤与参数（原图需自行重选）。
40. 「工作流」→ 启用规则、添加「ISO ≥ 1600 套 airy」，批量导出高 ISO 照片时该规则应命中；停用 / 删除 / 导入导出规则均生效；「批量导出」中途退出页面，通知栏仍显示进度并可点「取消」。
41. 「工作流」→ 切「波形图 / 矢量示波器 / 斑马纹」看预览区监视面板与过曝欠曝比例；开「广色域」导出 JPG 后用支持 ICC 的软件确认嵌入了 Display P3 profile，填版权后导出图应能读到 `dc:creator` / `dc:rights`；开「GPU 预览加速」仅调曝光 / 对比应明显更快且观感与关闭时一致，套 LUT 后自动回退 CPU。
42. 「工作流」→ 点「人物」生成 TFLite 端侧蒙版、点「天空 / 主体 / 背景」生成启发式蒙版，状态行显示方法与置信度；到「局部」里改蒙版密度、切「减去 / 相交」观察区域变化；「场景增强」给出多套方案且可撤销；「添加蒙版」区可新建「颜色范围 / 亮度范围」并调色相、容差、亮度上下限。

43. 标题行点「随系统 / 浅色 / 深色」循环切换主题，界面应立即变色且重启后保持；深色下预览 / 面板 / 对话框文字清晰可读。
44. 「光效 / 颜色 / 细节」拖动任一滑块偏离 0，数值左侧出现「↺」，点它或双击标签应归零；点右侧数值弹输入框，键入合法值确认生效、超范围自动夹取、非法值确认键禁用；预览下「调整概览 · 已改 N 项」点开应列出对应改动，「全部重置」后回到原图。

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
│   ├── NativeRaw.kt             // LibRaw JNI 桥接：16bit 原生解码（索尼 ARW 全系等）+ 抖动降位直写 Bitmap + 白平衡增益
│   ├── ColorTemperature.kt      // 相机白平衡增益 → 近似色温（McCamy 公式）
│   ├── RawLoader.kt             // Android 层：缓存临时文件 → LibRaw 原生解码 → DNG 兜底 → 内嵌预览兜底 → 合并 EXIF
│   └── RawInfo.kt               // 界面展示用 RAW 摘要（含原生解码 / 降采样标记）
├── lut/                         // CubeLut / CubeLutParser / LutProcessor / CubeExporter（导出 .cube）/ BuiltInLuts（清单由脚本生成）
├── adjust/
│   ├── ToneLutBuilder.kt        // 白平衡/曝光/影调/对比度/亮度/曲线 → 三通道 4097 级浮点表（附整数版兼容）
│   ├── FloatColorPipeline.kt    // 浮点调色主管线：LUT → 色调表 → 颜色 → 漏光 → 颗粒 → 暗角 → 蒙版 → 单次量化 + 抖动
│   ├── CurveMath.kt             // 单调三次 Hermite 插值 + 查表采样
│   ├── ColorOps.kt              // 自然饱和度/饱和度/8 色系 HSL/色彩分级（整数版 + applyFloat 浮点版）
│   ├── GrainEffect.kt           // 确定性胶片颗粒
│   ├── WhiteBalancePicker.kt    // 白平衡吸管 → 色温/色调参数反推
│   ├── MaskMath.kt              // 局部蒙版权重（渐变 / 椭圆 / 笔触 + 密度 / 擦除 / 硬度，纯函数）
│   ├── MaskBlurEffect.kt        // 局部模糊 / 马赛克（整图预计算 + 蒙版权重混合）
│   ├── AutoTone.kt              // 自动校色：直方图分位 + 灰世界统计 → 光效 / 白平衡建议
│   ├── AutoStraighten.kt        // 自动拉直：Sobel 边缘方向直方图 → 倾角 + 置信度
│   ├── LensCorrector.kt         // 镜头校正：径向畸变 / 暗角补偿 / 色散（双线性重采样）
│   ├── LayerBlender.kt          // 双重曝光 / 纹理叠加：6 种混合模式逐像素混合
│   ├── LocalMaskApplier.kt      // 局部蒙版按权重应用（整数版 + prepareFloat/applyFloat 浮点版）
│   ├── SpatialEffects.kt        // 锐化 / 清晰度 / 去雾 / 降噪 / 辉光 / 柔焦 / 色差
│   ├── HealProcessor.kt         // 修复笔：局部克隆 + 羽化
│   ├── ColorMatcher.kt          // 参考图追色：统计 → 参数
│   └── ColorGrader.kt           // 旧版整数调色总管（保留兼容与单测对照）
├── image/
│   └── Histogram.kt             // RGB + 亮度 256 级直方图
├── watermark/                   // WatermarkConfig / ExifWatermarkFormatter / WatermarkRenderer / FrameRenderer（留白画框）
├── export/
│   ├── ImageExporter.kt         // 编码（系统 / libjpeg-turbo 4:4:4）→ 可选写 EXIF → 插入 MediaStore；原图字节级无损复制
│   ├── NativeJpeg.kt            // libjpeg-turbo JNI 桥：4:4:4 / 4:2:0 高质量 JPEG 编码
│   ├── Tiff16Writer.kt          // 纯 Kotlin：16bit RGB TIFF 流式写出（基线 TIFF 6.0）
│   ├── CompareExporter.kt       // 前后对比拼图（横向 / 纵向 + 标签）
│   ├── ExportSettings.kt        // 导出选项模型 + 文件命名模板 / 目录清理
│   ├── ColorManagement.kt       // ICC v2 profile、APP2 嵌入、XMP-IPTC 版权（APP1）
│   ├── BatchRunner.kt           // 进程内批量执行器（规则 / AI / 逐张导出 / 进度）
│   └── ExportService.kt         // 前台服务 + 通知栏进度与取消
├── ai/                          // AI 2.0：模型 / 提示词 / 后端 / 解析 / 映射混合 / 离线顾问 / 存储
│   ├── AiModels.kt              // AiTask / AiProvider / AiConfig / AiVariant / AiSubjectHint / AiResult / 历史条目
│   ├── AiPrompt.kt              // 参数字典 + 任务规则 + 快捷指令清单 → 提示词
│   ├── AiClient.kt              // Gemini + OpenAI 兼容后端、模型回退、可读 HTTP 错误
│   ├── AiResponseParser.kt      // 容错 JSON 解析（代码块 / 解释文字 / 字符串数字 / 旧版顶层格式 / 数值夹取）
│   ├── AiApply.kt               // 方案 → EditParams（曲线 / 混色 / 分级 / 几何 / 主体径向蒙版）+ 强度混合
│   ├── AiEngine.kt              // 编排、离线兜底、当前参数摘要、LUT 清单
│   ├── AiBatchPlanner.kt        // 批量 AI 纯 Kotlin 编排：云端判定 / 请求 / 缓存键 / 方案选择 / 强度 / 命名序号 / 报告
│   ├── LocalSceneAdvisor.kt     // 纯 Kotlin 直方图 / 色彩统计 → 场景判定与保守建议（离线顾问）
│   ├── AiImageEncoder.kt        // 1024px 预览 base64 + 离线统计像素取样（Android 层）
│   ├── AiConfigStore.kt         // Key / 端点 / 模型本机存储（兼容旧版 gemini_api_key）
│   ├── AiProviderPresets.kt     // 国内 / 本地服务一键预设（端点 + 推荐模型 + Key 提示 + 视觉能力）
│   ├── AiHistoryStore.kt        // 最近 12 套方案（JSON 编解码）
│   └── AiVariantFormat.kt       // 方案摘要与标签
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
├── MainScreen.kt                // 顶部操作 + 预览 + 工具分页 + 各对话框（含 AI 批量 / 工作流 / 调整概览）
├── theme/Theme.kt + ThemePrefs.kt // 浅 / 深 / 跟随系统主题与本机持久化
├── WorkflowDialog.kt            // 工作流面板：步骤 / 工程 / 规则 / 监视 / 分割 / 色彩开关
├── EditorViewModel.kt           // 状态、撤销重做、防抖渲染、吸管、直方图、批量导出、批量 AI 修图、预设、AI
├── EditorUiState.kt             // UI 状态 + 工具分页枚举
├── sections/                    // 每个工具分页一个文件：AI/Presets/Light/Curve/Color/Hsl/Grading/Local/Detail/Effects/Film/Frame/Geometry/Heal/Lut/Watermark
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

app/src/main/cpp/
├── CMakeLists.txt               // 编译 LibRaw + libjpeg-turbo（静态）+ JNI 为 liblutraw.so
├── native_raw.cpp               // JNI：nativeOpen / nativePrepare / nativeInfo / nativeRenderToBitmap（16bit + 抖动）/ nativeWhiteBalance / nativeClose
├── native_jpeg.cpp              // JNI：libjpeg-turbo 4:4:4 / 4:2:0 JPEG 编码（ARGB → 文件）
├── libraw/                      // LibRaw 0.23.0（master b2065d2 精简源码，LGPL 2.1 / CDDL 双许可）
└── jpeg/                        // libjpeg-turbo 3.0.4 精简源码（BSD 三条款 / zlib 许可，关闭 SIMD 保证三 ABI 可编）

## 10. 性能与内存约定

- 预览图长边限制 **1440px**（`ImageProcessManager.PREVIEW_MAX_SIZE`），滑块实时可接受；参数变化经 100ms 防抖后只渲染最新一次。
- 导出默认按**原图分辨率**处理（不再设 8000px 硬上限）；仅全尺寸解码抛出 `OutOfMemoryError` 时退到长边 2048 重新解码并提示用户。按横条处理（约 200 万像素一条），浮点调色阶段每条缓冲约 3×200 万×4B ≈ 24MB（R/G/B 三个 FloatArray）外加约 8MB 像素条，按条释放，不做逐阶段整图拷贝。
- 浮点模式无调整时 `FloatColorPipeline.prepare` 返回 null，像素原样保留；空间滤波 / 水印 / 画框仍在 8bit 位图上进行。
- 无编辑且原图与导出格式同为 JPG / PNG、勾选保留 EXIF 时，`ImageExporter.copyOriginal` 直接把源文件字节流复制进 MediaStore，不做解码与重编码。
- 预览直方图按步长采样（最多统计约 16 万个像素）；几何变换后的底图在 ViewModel 缓存，滑动滑块时不会重复旋转 / 翻转。
- LUT 解析结果按路径缓存（`ConcurrentHashMap`），不会每次渲染都重新读文件。
- 所有耗时操作在 `Dispatchers.IO` / `Dispatchers.Default`。
- 撤销栈最多 60 步参数快照；450ms 内的连续参数变化合并成一步，避免拖动滑块刷爆内存。
- RAW 加载会把原文件复制到临时目录，解析完成即删。LibRaw 原生解码在桌面 JVM（x86_64）上：24MP Sony ARW 全尺寸约 1.6s、半尺寸预览约 0.25s，12–17MP DNG/NEF/CR2 全尺寸约 0.7–0.9s；手机端为 2–5 倍耗时。`nativePrepare` 完成后立即释放 LibRaw 内部缓冲，JNI 直接把 **16bit RGB 叠加 8×8 Bayer 抖动降位** 后写进 Bitmap（零拷贝），预览半尺寸比内嵌预览分辨率高得多但耗时只多零点几秒。DNG 自研解码在桌面 JVM 上 12MP 约 0.3–0.9s。非原生容器扫描按 256KB 分块做字节匹配，25MB 文件约 30ms。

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
| `EditParamsIdentityTest` | 默认参数为 identity；调色 / 曲线 / HSL / 分级 / 细节 / 胶片 / 蒙版 / 几何 / 画框 / 水印 / 修复 / 镜头 / 叠加各类改动均判定为非 identity；边界（LUT 强度 0、空文字水印、无笔触画笔）仍为 identity |
| `AutoToneTest` | 偏暗 / 过曝曝光方向、均衡中灰接近不变（含纯色退化直方图不瞎调对比）、暖偏移给负色温、黑位贴死提升黑位、空输入、变化量判定 |
| `AutoStraightenTest` | 抗锯齿斜线（±8° / ±12°）检出角度与方向、近水平不变、纯色无置信度 |
| `MaskEnhanceTest` | 蒙版密度缩放权重、画笔擦除减去已画区域、笔触硬度改变边缘、默认硬度兼容旧版 |
| `XmpPresetTest` | 属性 / 子元素两种写法、曝光 EV 换算、细节 / 胶片 / 分级 / HSL 映射、PV2012 曲线控制点、绝对色温忽略、非预设文本返回 null |
| `Tiff16WriterTest` | 小端 TIFF 头 / IFD 标签解析、尺寸与 16bit 位深、Make/Model 字符串、逐像素 RGB 值与无符号最大值（65535）回读一致 |
| `ExportSettingsTest` | 命名模板全占位符、序号单张留空、EXIF 缺失回退、非法字符清理、子目录去 `..` / 中文目录保留 |
| `CubeExporterTest` | 恒等参数导出恒等 LUT（R 最快顺序）、正曝光提亮中灰、空间类效果被忽略、标题清理 |
| `StoresTest` | 最近编辑序列化往返 / 去重置顶 / 上限截断 / 损坏文件容错；LUT 收藏切换 / 最近使用去重 / 序列化兼容 |
| `ColorTemperatureTest` | 中性增益 ≈ 6500K、暖光增益色温更低且在合理区间、非法增益返回 null、结果夹取 |
| `AiPromptTest` | 参数字典 / LUT 清单、四种任务分支、指令与当前参数摘要追加、超长指令截断、快捷指令去重 |
| `AiResponseParserTest` | 完整方案解析到全参数层、代码块 / 解释文字 / 字符串数字 / 缺字段、旧版顶层单方案兼容、极端数值夹取、点评任务空方案、字符串内大括号 JSON 提取、非法 / 过小主体框不生成蒙版、曲线点数不足 |
| `AiApplyTest` | 方案覆盖颜色参数并保留水印 / 画框 / 镜头 / 叠加、几何与主体径向蒙版坐标、无效主体跳过、强度 0 / 1 / 0.5 插值与结构项过半生效、曲线混合不越界 |
| `AiEngineTest` | 404 模型回退、解析失败换模型、429 不重试并给可读原因、自定义模型优先、兼容端点模型选择、云端失败降级离线顾问、当前参数摘要、LUT 清单 |
| `LocalSceneAdvisorTest` | 纯色统计范围 / 空输入、夜景 / 蓝天 / 人像 / 高调 / 灰雾场景判定、离线建议参数保守边界、便捷入口一致性 |
| `AiStoresTest` | 配置编解码往返与未来字段兼容、历史往返与上限 / 坏数据容错、结果转历史条目 |
| `AiVariantFormatTest` | 方案摘要字段、空方案「保持原状」、离线 / 云端标签与置信度 |
| `AiBatchPlannerTest` | 云端 / 离线判定、点评任务回退、请求不带单张参数摘要、缓存键稳定与区分、单 / 多方案选择、命名后缀与序号、中性 / 当前基线、强度插值与蒙版 id 递增、报告汇总、错误压行、设置说明 |
| `AiProviderPresetsTest` | 预设字段合法与去重、智谱免费视觉首推、套用保留 Key、DeepSeek 纯文本、按端点匹配容忍改模型 / 尾斜杠、自定义不命中、统计摘要与无图提示词、旧配置 sendImage 兼容、批量摘要透传与缓存键区分 |

| `EditHistoryTest` | 步骤记录与指针、同名合并、跳步后分支截断、撤销重做状态、工程编解码往返与坏数据容错、版本归一化 |
| `EditRulesTest` | 数值 / 文本条件各运算符、多条件 AND、停用规则、优先级选择、编解码容错、预置配方 id 有效 |
| `ScopeMonitorTest` | 波形图分箱与通道、矢量示波器中心、过曝欠曝比例、斑马纹、空输入 |
| `MaskRangeTest` | 颜色范围色相 / 容差 / 饱和度、亮度上下限、分割路径、布尔组合、蒙版默认值兼容 |
| `HeuristicSegmenterTest` | 天空上缘分割、主体与背景互补、空输入、盒式平滑归一化 |
| `ColorManagementTest` | ICC 头与 tag 表、P3 / sRGB 差异、APP2 / APP1 插段位置与载荷、XMP 转义、decorate 组合 |

| `EditSummaryTest` | 默认空概览、曝光 EV 方向、多项逐项列出、LUT 强度 0 不计、空文字水印不计、画框 / 修复点 / 暗角 / 颗粒分组、负号格式 |
| `ThemeModeTest` | 按名称解析、非法 / 空回退跟随系统、标签唯一 |

当前共 **340** 个 JVM 单元测试。DNG 夹具由 `python3 tools/make_test_dng.py app/src/test/resources/raw` 生成（仅标准库，已用 dcraw 交叉验证）。

原生解码（LibRaw JNI）不在 JVM 单测里运行（宿主 JVM 没有 Android `.so` / `Bitmap`，`NativeRaw.isAvailable()` 会自动为 false 走回退路径）；验证方式是编译同一份 `native_raw.cpp` / `native_jpeg.cpp` + libjpeg-turbo 成宿主机 `.so`，用真实样本跑通 `nativeOpen → nativePrepare → nativeInfo → nativeWhiteBalance → nativeRenderToBitmap → nativeEncode → nativeClose` 全链路：Sony NEX-VG900 ARW 6024×4024（1.6s）、半尺寸 3012×2012（0.25s）、iPhone 11 DNG 3024×4032（flip=6 旋正）、Leica M8 DNG 3920×2638、Nikon D3S NEF 4284×2844、Canon 400D CR2 3906×2602；v2.5 实测 Sony ARW 半尺寸 3012×2012 输出 `bits=16`、`cam_mul=[1884,1024,1464,1024]`，16bit + 抖动结果与旧版 8bit 逐像素平均误差 0.29（仅抖动 LSB 差异）；4:4:4 q100 编码的 JPEG 与解码位图平均误差 0.48、4:2:0 为 2.26，SOF 采样因子确认为 1×1:1×1:1×1 与 2×2:1×1:1×1，颜色无红蓝互换；Android `.so` 在 CI 中按 arm64-v8a / armeabi-v7a / x86_64 三个 ABI 编译进 APK。

## 13. 边界与已知限制

- 普通图片支持 JPG / PNG（WebP / HEIF 等能被系统解码的格式顺带可用，但未逐一测试）；RAW 支持见第 7 节：**LibRaw 0.23.0 原生解码**（索尼 ARW 全系列：未压缩 / ARW2 / ARQ 无损 / Compression 6 / 32766 ARW6，以及 DNG、CR2/CR3、NEF、RAF、ORF、RW2 等），自研 DNG 解码器兜底，内嵌 JPEG 预览最后兜底。
- 原生解码的边界：LibRaw 不支持的 RAW（极新机型 / 损坏文件 / 特殊格式）会依次回退自研 DNG 解码与内嵌 JPEG 预览，此时分辨率受内嵌预览限制（如部分 ARW 只有 1616×1080）；没有任何可用路径时提示「无法解析该 RAW 文件」。
- 原生解码输出为 LibRaw 处理后的 8bit sRGB（单次量化）；RAW 的镜头字段依赖容器 / 预览 EXIF，部分机型写在厂商 MakerNote 里读不到。
- 无损链路边界：浮点高精度只覆盖调色阶段（LUT / 色调 / 颜色 / 漏光 / 颗粒 / 暗角 / 局部蒙版 / 单次量化 + 抖动）；空间滤波（锐化 / 清晰度 / 去雾 / 降噪 / 辉光 / 柔焦 / 色差）、修复笔、水印、画框仍在 8bit 位图上处理。JPEG 导出本身是有损格式（质量 100 也经 DCT 量化），要完全无损请导出 PNG；无编辑同格式导出 JPG / PNG 时才走原文件字节复制（RAW 不适用，且未勾选保留 EXIF 时会重新编码以去掉 EXIF）。
- 全尺寸导出若真的 OOM 会降级到长边 2048 并在提示里标明「已降采样保存」；若降级后仍失败会报错，不会静默输出低分辨率成片。
- 单张编辑入口的 RAW 只能一次选一个（系统 Photo Picker 不列出 RAW）；批量走「批量 RAW」/「AI 批量 → 用文件选择器多选 RAW」的 SAF 多选。草稿里的 RAW Uri 依赖系统授予的持久读权限，文件被移动 / 清理后草稿恢复会失败。
- 不做相机 Wi-Fi、PTP、蓝牙、FTP、图库管理。
- 导出 PNG 时不写 EXIF（Android 平台对 PNG EXIF 支持有限）。
- 曲线 / 混色 / 分级为 CPU 逐像素实现，24MP 原图导出会慢至数秒级；预览因 1440px + 防抖仍然实时。
- v3.1 边界：深色主题为固定配色方案（未接 Material You 动态取色，保证可复现）；专业滑块的精确输入 / 归零目前接入光效 / 颜色 / 细节三个最常用面板，其余面板滑块仍为旧交互（点数值精确输入对所有 AdjustSlider 生效）；调整概览按「分组是否生效」概括曲线 / HSL / 分级等复杂项，不逐点列出。
- v3.0 边界：GPU 只加速「基础全局项」的预览（曝光 / 亮度 / 对比 / 饱和 / 色温），LUT / 曲线 / 分级 / 蒙版 / 空间效果仍走 CPU 浮点管线，导出永远是原 CPU 高精管线；嵌入的是最小 ICC v2 显示器 profile（描述 / 原色 / 曲线 / 版权），不是相机标定 profile；「软打样」语义为按 sRGB 模拟输出，不做逐像素色域映射预览；端侧人物分割用内置 Google MediaPipe `selfie_segmenter` TFLite 模型（244KB，Apache-2.0，随 APK 离线内置），天空 / 主体 / 背景是颜色与连通性的启发式分割，不是像素级深度学习抠图；分割掩码存应用私有目录 PNG，工程文件只包含路径，跨设备需重新生成；中英双语覆盖工作流与通知等关键资源，主体工具面板仍为中文。
- 批量导出逐张顺序处理，取消在下一张开始前生效（当前张会处理完）；AI 批量同理，且每张图要额外做一次分析（云端为一次网络请求，离线顾问为一次本地统计），因此单张耗时会比普通批量导出更长。
- AI 批量是「每张各自分析」而非「一次分析套全批」：同批照片的风格不会自动统一，需要统一风格请改用「批量导出」（当前参数 / 快照参数）；批量不写入 AI 历史重放列表，也不改变当前打开的图片与参数；命名模板里的 `{seq}` 在常规 JPG / PNG 导出路径下现在也会按导出顺序编号。
- AI 云端模式需要自备 API Key：国内服务（智谱 / 通义 / Kimi / 硅基流动 / 豆包 / DeepSeek）在「服务设置」一键填端点与推荐模型，只需补 Key；也支持 Gemini 与任意 OpenAI 兼容端点（存本机 SharedPreferences），需要网络；Key 不随预设 / XMP / .cube 导出。视觉模型只上传长边 1024px 的压缩预览，原图与 RAW 数据不上传；纯文本模型（sendImage=false）完全不传图、只发统计摘要，语义理解弱于视觉模型。预设中的免费 / 额度信息以各家官方当前政策为准。未配 Key 或云端失败自动用离线统计顾问，离线顾问不是深度学习模型，只给保守的影调 / 色彩建议；app 未内置端到端修图大模型（需专门训练与数百 MB 以上体积），端侧内置的是 TFLite 人物分割与离线统计顾问。
- AI 方案只覆盖参数层：全局调整 / 曲线（RGB 主曲线）/ 混色 / 分级 / 细节 / 胶片 / LUT / 拉直 / 裁剪 / 主体径向蒙版；不生成像素、不做像素级分割或物体消除，主体框是模型给的大致范围（羽化椭圆），不是精确抠图。
- AI 强度滑杆对数值类参数线性插值，LUT / 裁剪 / 新增蒙版等结构项在强度过半后才生效；AI 方案走统一撤销栈，撤销后强度滑杆仍可基于套用前快照继续调整。
- 预设里的 LUT 是私有目录的绝对路径，跨设备导入预设时如果对端没有同名 LUT，该 LUT 会被忽略，其余参数照常生效；使用 zip 分享包可把 LUT 一起带走。
- 参考图追色只反推曝光 / 对比 / 色温 / 色调 / 饱和度五项全局参数，不做像素级色彩迁移，也不改变 HSL 与分级。
- 修复笔为本地克隆修复（取样→羽化覆盖），不做 AI 内容生成 / 消除；修复点坐标基于源图，若先旋转 / 裁剪再点，位置按当前画面计算，建议先修复再裁剪。
- 局部画笔是点按叠加圆形笔触（硬度 / 流量 / 密度 / 擦除可调，可撤销最后一笔 / 清空），不支持连续涂抹轨迹。局部模糊 / 马赛克是整图预计算模糊（或马赛克）图后按蒙版权重混合，非真正的散景深度模拟。
- 画框会扩大导出画布尺寸；PNG 导出不写 EXIF 偏移信息。
- 内置 LUT 由脚本生成；`BuiltInLuts.VERSION` 升级后首次启动会覆盖私有目录里的同名内置 `.cube`（若你恰好导入了同名文件，也会被内置版本替换）。
- 内置 LUT 的 17³ 网格对肤色与高光过渡做了平滑处理，但极端色（如高饱和霓虹灯）会因色域映射而略有去饱和，这是为了避免偏色与色带。
- **16bit TIFF 直出**只在「无空间类效果」（锐化 / 清晰度 / 去雾 / 降噪 / 辉光 / 柔焦 / 色差 / 局部模糊马赛克 / 水印 / 画框 / 叠加 / 修复全中性）时走纯浮点 16bit 写出；有任何空间效果时先完成 8bit 管线再无损扩位成 16bit TIFF（此时精度上限仍是 8bit 成品）。
- **导出 .cube** 只烘焙颜色类步骤（LUT / 光效 / 曲线 / 混色 / 分级），空间类效果（颗粒 / 漏光 / 暗角 / 蒙版 / 细节 / 叠加）与构图 / 水印无法由 3D LUT 表达，导出时自动忽略。
- **XMP 导入**只映射全局调色项；Lightroom 的局部调整、镜头配置文件校正、AI 蒙版、绝对色温（如 5600K）无法对应本应用参数，会被忽略。
- **镜头校正**是手动径向模型（无镜头配置文件数据库），畸变 / 色散需要目视调整；自动拉直只统计近水平强边缘，建筑 / 地平线效果好，纯色或无直线画面会提示置信度不足。
- **双重曝光**叠加图按 cover 居中裁切，不提供位置 / 旋转编辑；logo 与叠加素材导入后存应用私有目录，清除应用数据会删除。
- 机内白平衡色温（≈ xxxxK）由 `cam_mul` 增益经 McCamy 公式近似换算，不同厂商归一化方式不同，仅供参考。
- 复制 / 粘贴参数只复制颜色类（LUT / 光效 / 曲线 / 混色 / 分级 / 细节 / 胶片），构图 / 水印 / 蒙版 / 修复 / 镜头 / 叠加保持当前图不变。
