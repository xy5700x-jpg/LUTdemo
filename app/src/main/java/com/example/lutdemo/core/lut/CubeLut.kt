package com.example.lutdemo.core.lut

/**
 * 解析后的 3D LUT。
 *
 * 数据按 .cube 标准顺序存放：红色变化最快，因此
 * `index = ((b * size + g) * size + r) * 3`，三个分量依次为 R、G、B 的目标值（0f..1f）。
 *
 * @param title     .cube 文件里的 TITLE（可为空）
 * @param size      LUT_3D_SIZE，常见 17 / 33 / 65
 * @param domainMin 输入取值范围下限，默认 (0,0,0)
 * @param domainMax 输入取值范围上限，默认 (1,1,1)
 * @param data      长度必须为 size*size*size*3 的 RGB 浮点数组
 */
class CubeLut(
    val title: String?,
    val size: Int,
    val domainMin: FloatArray = floatArrayOf(0f, 0f, 0f),
    val domainMax: FloatArray = floatArrayOf(1f, 1f, 1f),
    val data: FloatArray
) {
    init {
        require(size >= 2) { "LUT_3D_SIZE 至少为 2，当前为 $size" }
        require(data.size == size * size * size * 3) {
            "LUT 数据长度非法：期望 ${size * size * size * 3}，实际 ${data.size}"
        }
    }

    override fun toString(): String = "CubeLut(title=$title, size=$size)"
}
