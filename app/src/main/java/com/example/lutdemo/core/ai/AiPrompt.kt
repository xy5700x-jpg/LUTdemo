package com.example.lutdemo.core.ai

/**
 * AI 提示词构造。
 *
 * 核心约定：模型只返回**参数 JSON**，不返回图片、不生成像素。
 * 客户端把参数喂给本机浮点调色管线出图，因此 AI 不会降低画质，也不影响 RAW / 16bit 链路。
 */
object AiPrompt {

    /** 一键可达的常用自然语言指令 */
    val QUICK_INSTRUCTIONS: List<String> = listOf(
        "日系清新", "电影感青橙", "复古胶片", "黑白质感",
        "暖调人像", "蓝调夜景", "通透风景", "低饱和灰调",
        "把天空更蓝", "提亮暗部但保留氛围", "压高光、加一点颗粒"
    )

    private val BASE_RULES = """
你是资深摄影师兼修图师。请分析这张照片（主体、光线、影调、色调、主要问题），
只输出 JSON，不要 markdown 代码块，不要任何解释文字。

参数取值范围（-100..100，0 为不变；标注 0..100 的不能为负；标注 0..1 的是归一化比例）：
全局：exposure brightness contrast highlights shadows whites blacks saturation vibrance
      temperature tint vignette(0..100) grain(0..100) grainSize(0..100)
曲线 curve：[[x,y], ...]，x/y 都是 0..1，至少含 [0,0] 与 [1,1]，最多 6 个点；空数组表示不动
混色 hsl：{"red":{h,s,l},"orange":{...},"yellow":{...},"green":{...},"aqua":{...},"blue":{...},"purple":{...},"magenta":{...}}
      只写需要调整的色系，每个 h/s/l 都是 -100..100
分级 grading：{"shadows":[色相0..360,饱和度0..100],"midtones":[...],"highlights":[...],"balance":-100..100}
细节 detail：{"sharpen":0..100,"clarity":-100..100,"dehaze":-100..100,"denoise":0..100,"texture":-100..100}
胶片 film：{"glow":0..100,"lightLeak":0..100,"softFocus":0..100,"chroma":0..100}
几何：straighten(-45..45，正值顺时针)；crop=[left,top,right,bottom] 归一化 0..1，不裁剪时省略
主体 subject：{"box":[left,top,right,bottom] 归一化,"invert":false,"label":"主体","exposure":..,"contrast":..,
      "saturation":..,"vibrance":..,"temperature":..,"tint":..}
      box 是画面主体的大致范围，用于生成一个羽化径向蒙版；invert=true 表示只调整主体之外
其它：lut 从下方清单选 id 或 "none"；lutStrength 0..100；confidence 0..100；scene 不超过 20 字；summary 不超过 30 字

判断原则：人像优先保肤色；夜景可偏冷并压高光；食物提饱和与暖度；逆光/灰雾提对比与暗部；
雪景/海边可明亮通透；街拍可青橙或复古；黑白场景用 bw_*。参数要保守，避免过曝、避免肤色发青。
局部与几何建议只在明显有帮助时给出，宁可省略也不要乱裁剪。
""".trimIndent()

    /** 按任务与上下文生成完整提示词 */
    fun build(request: AiRequest): String = buildString {
        append(BASE_RULES)
        append("\n\n可选 LUT id 清单：\n")
        append(request.lutChoices.ifBlank { "（无可用内置 LUT，请一律填 \"none\"）" })
        append("\n\n输出 JSON 结构：\n")
        append(
            """
{"scene":"画面描述","critique":"文字点评，仅点评任务需要",
 "variants":[
  {"name":"方案名","summary":"修图思路","lut":"id或none","lutStrength":0..100,"confidence":0..100,
   "exposure":..,"brightness":..,"contrast":..,"highlights":..,"shadows":..,"whites":..,"blacks":..,
   "saturation":..,"vibrance":..,"temperature":..,"tint":..,"vignette":..,"grain":..,"grainSize":..,
   "curve":[[0,0],[1,1]],"hsl":{},"grading":{},"detail":{},"film":{},
   "straighten":0,"crop":[0,0,1,1],"subject":null}
 ]}
""".trimIndent()
        )
        append("\n\n本次任务：")
        append(taskRules(request.task))
        if (request.instruction.isNotBlank()) {
            append("\n用户指令（优先级最高，必须尽量满足）：").append(request.instruction.take(200))
        }
        if (request.currentSummary.isNotBlank()) {
            append("\n当前客户端已生效的参数摘要（可在此基础上给建议，不要重复叠加）：\n")
            append(request.currentSummary.take(1200))
        }
        if (request.statsSummary.isNotBlank()) {
            append("\n\n注意：本次未附带图片（模型不支持图片输入）。以下是照片的客观像素统计，")
            append("请据此推断场景、光线与色调；参数保持保守，scene/summary 不要编造具体画面内容：\n")
            append(request.statsSummary.take(600))
        }
    }

    private fun taskRules(task: AiTask): String = when (task) {
        AiTask.AUTO -> """
自动修图：只给 1 个方案，做「自然还原 + 轻度风格化」，参数保守（多数绝对值不超过 35），
不要给 crop / subject，除非画面明显倾斜或主体明显欠曝。critique 可留空。
""".trimIndent()

        AiTask.INSTRUCTION -> """
指令修图：只给 1 个方案。先理解用户想要的效果，再把它翻译成上面的参数；
与指令无关的全局缺陷（欠曝、灰雾、偏色）可以顺手小幅修正。critique 可留空。
""".trimIndent()

        AiTask.STYLES -> """
风格候选：给 3 个差异明显的方案，name 分别为「自然还原」「胶片氛围」「风格化」，
分别选不同的 lut 与不同的曲线/分级，让用户能一眼比较。不要给 crop / subject。critique 可留空。
""".trimIndent()

        AiTask.CRITIQUE -> """
参数点评：variants 必须是空数组；在 critique 里用简洁中文写 3~5 条具体改进建议，
每条都要带上可操作的参数方向（例如「高光再压 10，避免窗外过曝」），
不要输出方案、不要复述画面内容以外的套话。
""".trimIndent()
    }
}
