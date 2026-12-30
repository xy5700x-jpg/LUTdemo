package com.example.lutdemo.ui.sections

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.example.lutdemo.ui.EditorUiState
import com.example.lutdemo.ui.EditorViewModel
import com.example.lutdemo.ui.components.AdjustSlider
import com.example.lutdemo.ui.components.SectionCard

/** 「胶片」分页：辉光、漏光、柔焦、色差（胶片氛围包） */
@Composable
fun FilmSection(state: EditorUiState, viewModel: EditorViewModel) {
    val film = state.params.film
    SectionCard(title = "胶片氛围") {
        AdjustSlider(
            label = "辉光（高光溢出）",
            value = film.glow,
            valueRange = 0f..100f,
            onChange = { v -> viewModel.updateFilm { it.copy(glow = v) } }
        )
        AdjustSlider(
            label = "漏光",
            value = film.lightLeak,
            valueRange = 0f..100f,
            onChange = { v -> viewModel.updateFilm { it.copy(lightLeak = v) } }
        )
        AdjustSlider(
            label = "柔焦",
            value = film.softFocus,
            valueRange = 0f..100f,
            onChange = { v -> viewModel.updateFilm { it.copy(softFocus = v) } }
        )
        AdjustSlider(
            label = "色差（径向）",
            value = film.chroma,
            valueRange = 0f..100f,
            onChange = { v -> viewModel.updateFilm { it.copy(chroma = v) } }
        )
        Text(
            text = "辉光把高光模糊后 screen 叠加，模拟柔光镜 / 胶片高光溢出；" +
                "漏光是右上角斜向渗入的暖色光斑；柔焦整体柔化；色差让 R/B 通道沿半径反向偏移。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
