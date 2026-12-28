package com.example.lutdemo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lutdemo.ui.AiResult
import com.example.lutdemo.ui.theme.Ld

/**
 * 「AI 修图」面板：一键分析 → 直接套用推荐风格与参数 → 卡片说明改了什么。
 */
@Composable
fun AiPanel(
    loading: Boolean,
    result: AiResult?,
    onAi: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        // 说明卡
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.linearGradient(
                        listOf(Color(0x1CE4B04E), Color(0x06FFFFFF))
                    ),
                    shape = RoundedCornerShape(16.dp)
                )
                .border(1.dp, Color(0x2EE4B04E), RoundedCornerShape(16.dp))
                .padding(15.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .background(Color(0x1FE4B04E), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                LdIcon(LdIconKind.SPARKLE, size = 14.dp, color = Ld.Accent)
            }
            Spacer(Modifier.width(11.dp))
            Column {
                Text(
                    text = "AI 自动修图",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ld.Txt
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "识别场景（人像 / 风光 / 夜景），自动匹配风格 LUT 与调色参数，一次生成结果。",
                    fontSize = 10.5.sp,
                    lineHeight = 16.sp,
                    color = Ld.Dim
                )
            }
        }

        Spacer(Modifier.height(13.dp))

        GoldButton(
            text = if (loading) "AI 正在分析画面…" else "一键 AI 修图",
            loading = loading,
            icon = LdIconKind.SPARKLE,
            onClick = onAi
        )

        if (result != null) {
            Spacer(Modifier.height(13.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x0AFFFFFF), RoundedCornerShape(14.dp))
                    .border(1.dp, Ld.Line, RoundedCornerShape(14.dp))
                    .padding(13.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "分析完成",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ld.Accent
                    )
                    Text(
                        text = result.scene,
                        fontSize = 9.5.sp,
                        color = Ld.Dim2,
                        modifier = Modifier
                            .border(1.dp, Ld.Line, RoundedCornerShape(99.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = result.summary,
                    fontSize = 11.sp,
                    lineHeight = 17.sp,
                    color = Color(0xFFB5B5BE)
                )
                if (result.tags.isNotEmpty()) {
                    Spacer(Modifier.height(9.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        result.tags.forEach { tag ->
                            Text(
                                text = tag,
                                fontSize = 9.5.sp,
                                color = Color(0xFF9C9CA6),
                                modifier = Modifier
                                    .background(Color(0x0EFFFFFF), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
