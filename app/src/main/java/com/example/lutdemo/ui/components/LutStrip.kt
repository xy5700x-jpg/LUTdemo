package com.example.lutdemo.ui.components

import androidx.compose.animation.core.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.lutdemo.core.lut.BuiltInLuts
import com.example.lutdemo.ui.LutPreview
import com.example.lutdemo.ui.theme.Ld

/**
 * 胶片风格条：横向滚动的缩略图，第一格是「原图」。
 *
 * 缩略图本身就是「同一张照片套上该 LUT」的结果，所以不用看名字也能判断风格。
 * 选中时缩略图会轻微放大 + 金色描边，触感明确。
 */
@Composable
fun LutStrip(
    previews: List<LutPreview>,
    originalThumb: android.graphics.Bitmap?,
    selectedPath: String?,
    onSelect: (LutPreview?) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        item(key = "original") {
            LutThumb(
                name = "原图",
                bitmap = originalThumb,
                selected = selectedPath == null,
                onClick = { onSelect(null) }
            )
        }
        items(previews, key = { it.id }) { preview ->
            LutThumb(
                name = preview.name,
                bitmap = preview.thumb,
                selected = preview.path == selectedPath,
                onClick = { onSelect(preview) }
            )
        }
    }
}

/** 单张风格缩略图（含选中放大与描边动效） */
@Composable
private fun LutThumb(
    name: String,
    bitmap: android.graphics.Bitmap?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.06f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 620f),
        label = "lutScale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) Ld.Accent else Color(0x14FFFFFF),
        animationSpec = tween(240),
        label = "lutBorder"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) Ld.Accent else Ld.Dim2,
        animationSpec = tween(240),
        label = "lutLabel"
    )

    Column(
        modifier = Modifier
            .width(60.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(RoundedCornerShape(13.dp))
                .background(Ld.Card)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(13.dp)
                )
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Ld.Card2, Ld.Card)
                            )
                        )
                )
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = name,
            fontSize = 9.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = labelColor,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
