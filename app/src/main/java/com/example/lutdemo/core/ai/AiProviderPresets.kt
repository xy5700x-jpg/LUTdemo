package com.example.lutdemo.core.ai

/**
 * 国内 / 本地 AI 服务的一键预设。
 *
 * 全部走 OpenAI 兼容 `/chat/completions` 协议，因此复用 [OpenAiCompatibleBackend]，
 * 不需要为每家单独写后端；用户点一下即可填好端点与推荐模型，只需再补自己的 Key。
 *
 * @param vision 推荐模型是否支持图片输入。false（如 deepseek-chat）时客户端
 *               自动切「纯文本模式」：不上传预览图，只发画面统计摘要。
 * @param free   推荐模型是否完全免费（以官方当前政策为准）
 * @param keyHint 去哪里申请 Key（纯本地服务为使用说明）
 */
data class AiProviderPreset(
    val id: String,
    val label: String,
    val baseUrl: String,
    val model: String,
    val vision: Boolean,
    val free: Boolean,
    val keyHint: String,
    val note: String
)

/**
 * 预设清单：优先推荐「国内直连 + 免费 + 支持图片」的组合。
 *
 * 模型名与端点以各家官方文档为准；预设只是默认值，用户仍可在设置里自由改写。
 */
object AiProviderPresets {

    /** 智谱 GLM：glm-4v-flash 完全免费且支持图片，国内直连，作为首推 */
    val ZHIPU = AiProviderPreset(
        id = "zhipu",
        label = "智谱GLM",
        baseUrl = "https://open.bigmodel.cn/api/paas/v4",
        model = "glm-4v-flash",
        vision = true,
        free = true,
        keyHint = "在 open.bigmodel.cn 注册 → 控制台「API Keys」创建密钥",
        note = "glm-4v-flash 为完全免费的视觉模型；也可换 glm-4.6v-flash（免费）或 glm-4v-plus（付费更强）"
    )

    /** 阿里通义千问：百炼 OpenAI 兼容模式，新用户有免费额度 */
    val QWEN = AiProviderPreset(
        id = "qwen",
        label = "通义千问",
        baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        model = "qwen-vl-max",
        vision = true,
        free = false,
        keyHint = "在阿里云百炼控制台（bailian.console.aliyun.com）创建 API Key",
        note = "新用户有免费额度；也可换 qwen-vl-plus 或 qwen2.5-vl-72b-instruct"
    )

    /** 月之暗面 Kimi：注意要用 vision 后缀的模型才支持图片 */
    val KIMI = AiProviderPreset(
        id = "kimi",
        label = "Kimi",
        baseUrl = "https://api.moonshot.cn/v1",
        model = "moonshot-v1-8k-vision-preview",
        vision = true,
        free = false,
        keyHint = "在 platform.moonshot.cn 创建 API Key",
        note = "需使用带 vision 的模型；普通 moonshot-v1-8k 不支持图片输入"
    )

    /** 硅基流动：开源模型聚合平台，部分模型免费 */
    val SILICONFLOW = AiProviderPreset(
        id = "siliconflow",
        label = "硅基流动",
        baseUrl = "https://api.siliconflow.cn/v1",
        model = "Qwen/Qwen2.5-VL-72B-Instruct",
        vision = true,
        free = false,
        keyHint = "在 siliconflow.cn 注册 → 「API 密钥」创建",
        note = "聚合多家开源模型，部分模型免费；可在模型广场换其它 VL（视觉）模型"
    )

    /** 火山方舟（豆包）：需先在控制台开通模型 */
    val ARK = AiProviderPreset(
        id = "ark",
        label = "豆包方舟",
        baseUrl = "https://ark.cn-beijing.volces.com/api/v3",
        model = "doubao-seed-1-6-250615",
        vision = true,
        free = false,
        keyHint = "在火山方舟控制台（console.volcengine.com/ark）创建 API Key 并开通模型",
        note = "doubao-seed-1.6 支持图片；模型名也可填推理接入点 ID（ep- 开头）"
    )

    /** DeepSeek：纯文本模型，自动走「统计摘要」模式，不传图 */
    val DEEPSEEK = AiProviderPreset(
        id = "deepseek",
        label = "DeepSeek",
        baseUrl = "https://api.deepseek.com/v1",
        model = "deepseek-chat",
        vision = false,
        free = false,
        keyHint = "在 platform.deepseek.com 创建 API Key",
        note = "纯文本模型：自动改为只发画面统计摘要、不上传图；对画面内容的语义理解弱于视觉模型"
    )

    /** 本地 Ollama：零费用、零上传，需要一台跑 Ollama 的电脑 */
    val OLLAMA = AiProviderPreset(
        id = "ollama",
        label = "本地Ollama",
        baseUrl = "http://10.0.2.2:11434/v1",
        model = "qwen2.5vl:7b",
        vision = true,
        free = true,
        keyHint = "无需 Key：先在电脑执行 ollama pull qwen2.5vl:7b 并启动 Ollama",
        note = "10.0.2.2 是模拟器访问宿主机的地址；真机请填电脑局域网 IP，如 http://192.168.1.10:11434/v1"
    )

    val ALL: List<AiProviderPreset> = listOf(ZHIPU, QWEN, KIMI, SILICONFLOW, ARK, DEEPSEEK, OLLAMA)

    /** 套用预设：填端点 + 推荐模型，并按模型能力决定是否传图；保留用户已填的 Key */
    fun apply(config: AiConfig, preset: AiProviderPreset): AiConfig = config.copy(
        provider = AiProvider.OPENAI_COMPATIBLE,
        baseUrl = preset.baseUrl,
        model = preset.model,
        sendImage = preset.vision
    )

    /**
     * 当前配置命中的预设（按端点地址匹配，允许用户自行改模型名）。
     * 用于设置界面高亮 chip 与展示对应的 Key 申请提示；自定义端点返回 null。
     */
    fun match(config: AiConfig): AiProviderPreset? {
        if (config.provider != AiProvider.OPENAI_COMPATIBLE) return null
        val base = config.baseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return null
        return ALL.firstOrNull { it.baseUrl == base }
    }
}