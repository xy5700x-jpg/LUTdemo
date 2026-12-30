#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
生成 LUTdemo 的内置风格 LUT（.cube）与 Kotlin 清单。

用法：
    python3 tools/generate_luts.py            # 重新生成 assets/luts/*.cube 与 BuiltInLuts.kt
    python3 tools/generate_luts.py --check    # 只检查脚本与仓库中生成结果是否一致，不写文件

设计目标：**效果真实、克制**，而不是把画面染成浓重的滤镜色。
所以每个风格都在 OKLab 感知均匀色彩空间里分阶段处理：

    1. 白平衡（线性光通道增益）
    2. 分色相带 HSL（只影响足够有彩度的像素，肤色可单独保护）
    3. 整体饱和度（高光 / 阴影可分别去饱和，模拟胶片高光滚降）
    4. 影调曲线（单调三次 Hermite 插值）+ 黑位抬升 / 高光褪色
    5. 阴影 / 高光分离染色（权重随亮度平滑变化，纯黑纯白不会被染色）
    6. 色域映射（超界时只降低彩度，不硬裁剪，避免色相偏移与色带）

黑白风格使用通道混合器（不同「胶片」对 R/G/B 的感光度不同）+ 曲线 + 纸基染色。

脚本只依赖 numpy；生成结果完全确定（无随机数）。
"""

from __future__ import annotations

import argparse
import json
import math
import os
import sys
from dataclasses import dataclass, field
from typing import Tuple

import numpy as np

# ---------------------------------------------------------------------------
# 元数据
# ---------------------------------------------------------------------------

#: 内容版本：每次修改下面的风格定义 / 生成算法后 +1。
#: 应用启动时比对此版本，旧版本残留在私有目录里的 LUT 会被自动覆盖。
CATALOG_VERSION = 3

LUT_SIZE = 17

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "luts")
KOTLIN_FILE = os.path.join(
    ROOT, "app", "src", "main", "java", "com", "example", "lutdemo", "core", "lut", "BuiltInLuts.kt"
)


@dataclass(frozen=True)
class Spec:
    """一个内置风格的完整描述（同时作为生成器参数）。"""

    id: str
    name: str
    group: str
    subtitle: str

    # --- 影调 ---
    curve: Tuple[Tuple[float, float], ...] = ((0.0, 0.0), (1.0, 1.0))
    lift: float = 0.0  # 黑位抬升（哑光胶片感）
    fade: float = 0.0  # 高光褪色（最高亮度压到 1 - fade）

    # --- 颜色（彩色风格） ---
    wb: Tuple[float, float, float] = (1.0, 1.0, 1.0)  # 线性光 R/G/B 增益
    sat: float = 1.0  # 全局饱和度倍率
    sat_shadow: float = 1.0  # 阴影额外饱和倍率（暗部 1.0 = 不变）
    sat_high: float = 1.0  # 高光额外饱和倍率（< 1 让高光更干净）
    shadow_tint: Tuple[float, float] = (0.0, 0.0)  # 阴影染色（OKLab a, b）
    high_tint: Tuple[float, float] = (0.0, 0.0)  # 高光染色（OKLab a, b）
    tint_gamma: float = 1.6  # 分离染色权重的亮度指数
    bands: Tuple[Tuple[float, float, float, float, float], ...] = ()
    """分色相带调整：(中心色相°, 宽度°, 色相偏移°, 饱和度倍率, 亮度增减)。

    OKLab 色相参考：红 29°、橙/肤色 50~60°、黄 105°、绿 142°、青 195°、蓝 264°、紫 300°、洋红 331°。
    色相角度减小 = 红→橙→黄→绿→青→蓝；增加 = 反方向。
    """

    # --- 黑白 ---
    mono: bool = False
    mix: Tuple[float, float, float] = (0.30, 0.55, 0.15)  # 黑白通道混合（自动归一化）


# 常用曲线（控制点：x 亮度 0..1，y 输出亮度 0..1；用单调三次 Hermite 插值）
def _pts(*pairs: Tuple[float, float]) -> Tuple[Tuple[float, float], ...]:
    return tuple(pairs)


C_SOFT = _pts((0.0, 0.012), (0.25, 0.235), (0.5, 0.505), (0.75, 0.775), (1.0, 0.990))
C_LINEAR = _pts((0.0, 0.0), (0.25, 0.25), (0.5, 0.5), (0.75, 0.75), (1.0, 1.0))
C_CONTRAST = _pts((0.0, 0.0), (0.25, 0.21), (0.5, 0.50), (0.75, 0.795), (1.0, 1.0))
C_FILM = _pts((0.0, 0.02), (0.22, 0.205), (0.5, 0.515), (0.78, 0.805), (1.0, 0.975))
C_BRIGHT = _pts((0.0, 0.04), (0.25, 0.27), (0.5, 0.545), (0.75, 0.795), (1.0, 0.975))
C_LOW = _pts((0.0, 0.03), (0.25, 0.25), (0.5, 0.51), (0.75, 0.765), (1.0, 0.96))
C_FADE = _pts((0.0, 0.05), (0.25, 0.275), (0.5, 0.545), (0.75, 0.79), (1.0, 0.97))


LUTS = [
    # ===================================================================== 胶片
    Spec(
        id="fuji_classic",
        name="富士经典",
        group="胶片",
        subtitle="Classic Chrome · 冷影低饱和",
        curve=_pts((0.0, 0.0), (0.22, 0.20), (0.5, 0.52), (0.78, 0.81), (1.0, 1.0)),
        wb=(0.985, 1.0, 1.02),
        sat=0.86,
        sat_high=0.92,
        shadow_tint=(-0.008, -0.018),
        high_tint=(0.008, 0.008),
        bands=(
            (255, 26, -8, 0.92, -0.02),  # 蓝天压暗向青
            (142, 24, 4, 0.80, -0.012),  # 绿植偏暗青绿
            (55, 26, -4, 0.95, -0.005),  # 肤色微红
            (32, 18, -3, 0.96, 0.0),
        ),
    ),
    Spec(
        id="portra_warm",
        name="人像暖肤",
        group="胶片",
        subtitle="Kodak Portra · 柔和暖肤",
        curve=C_SOFT,
        wb=(1.03, 1.0, 0.975),
        sat=0.92,
        sat_high=0.90,
        shadow_tint=(-0.004, 0.004),
        high_tint=(0.012, 0.016),
        bands=(
            (55, 28, -2, 1.03, 0.010),  # 肤色柔和提亮、略偏暖红
            (142, 24, 6, 0.80, 0.005),  # 绿植青绿、降饱和
            (255, 24, -4, 0.86, 0.0),  # 蓝天柔和
            (105, 16, -4, 0.88, 0.0),
        ),
    ),
    Spec(
        id="kodak_400",
        name="柯达400",
        group="胶片",
        subtitle="Ultramax 400 · 暖调浓郁",
        curve=_pts((0.0, 0.012), (0.25, 0.242), (0.5, 0.51), (0.75, 0.788), (1.0, 0.992)),
        wb=(1.04, 1.0, 0.955),
        sat=1.08,
        sat_high=0.92,
        shadow_tint=(0.004, -0.002),
        high_tint=(0.006, 0.022),
        bands=(
            (55, 26, -2, 1.05, 0.008),
            (255, 24, -5, 1.02, -0.015),
            (142, 22, 4, 0.95, 0.004),
            (32, 18, -2, 1.05, 0.0),
        ),
    ),
    Spec(
        id="kodak_gold",
        name="柯达金200",
        group="胶片",
        subtitle="Gold 200 · 金色怀旧",
        curve=_pts((0.0, 0.05), (0.2, 0.20), (0.5, 0.49), (0.8, 0.82), (1.0, 0.93)),
        wb=(1.06, 1.0, 0.93),
        sat=1.05,
        sat_high=0.94,
        shadow_tint=(0.006, 0.006),
        high_tint=(0.006, 0.030),
        bands=(
            (55, 26, 0, 1.08, 0.012),
            (255, 24, -4, 0.95, -0.01),
            (142, 24, -6, 0.90, 0.0),
            (105, 18, -4, 1.02, 0.0),
        ),
    ),
    Spec(
        id="fuji_400h",
        name="富士400H",
        group="胶片",
        subtitle="Pro 400H · 清冷通透",
        curve=_pts((0.0, 0.03), (0.25, 0.26), (0.5, 0.52), (0.75, 0.77), (1.0, 0.96)),
        wb=(0.985, 1.0, 1.015),
        sat=0.92,
        sat_high=0.86,
        shadow_tint=(-0.008, 0.004),
        high_tint=(-0.002, 0.006),
        bands=(
            (142, 26, 4, 0.90, 0.012),
            (255, 24, -5, 0.90, 0.008),
            (55, 26, 0, 1.0, 0.012),
        ),
    ),
    Spec(
        id="superia_200",
        name="富士200",
        group="胶片",
        subtitle="Superia · 绿调日常",
        curve=C_CONTRAST,
        wb=(0.985, 1.01, 0.99),
        sat=1.03,
        sat_high=0.95,
        shadow_tint=(-0.010, 0.006),
        high_tint=(0.002, 0.002),
        bands=(
            (142, 24, 4, 1.0, 0.004),
            (255, 24, -7, 1.0, -0.005),
            (55, 26, -2, 1.04, 0.006),
            (32, 18, -2, 1.05, 0.0),
        ),
    ),
    Spec(
        id="cinestill_800t",
        name="钨丝800T",
        group="胶片",
        subtitle="CineStill 800T · 青蓝夜景",
        curve=C_FILM,
        wb=(0.90, 0.99, 1.14),
        sat=0.98,
        sat_high=0.94,
        shadow_tint=(-0.012, -0.020),
        high_tint=(0.0, 0.008),
        bands=(
            (255, 24, -4, 1.0, -0.010),
            (32, 18, 4, 1.18, 0.012),  # 红色保留鲜亮
            (142, 22, 4, 0.78, 0.0),
            (55, 26, 0, 0.98, 0.004),
        ),
    ),
    Spec(
        id="velvia_50",
        name="富士Velvia",
        group="胶片",
        subtitle="Velvia 50 · 艳丽风光",
        curve=C_CONTRAST,
        sat=1.18,
        sat_high=0.96,
        shadow_tint=(-0.002, -0.004),
        high_tint=(0.002, 0.004),
        bands=(
            (255, 24, -4, 1.12, -0.02),
            (142, 24, 0, 1.08, -0.01),
            (32, 18, 0, 1.08, 0.0),
            (195, 20, -2, 1.08, 0.0),
        ),
    ),
    Spec(
        id="agfa_vista",
        name="爱克发200",
        group="胶片",
        subtitle="Agfa Vista · 暖红怀旧",
        curve=_pts((0.0, 0.02), (0.25, 0.245), (0.5, 0.52), (0.75, 0.785), (1.0, 0.985)),
        wb=(1.045, 0.995, 0.955),
        sat=1.10,
        sat_high=0.94,
        shadow_tint=(0.012, 0.004),
        high_tint=(0.010, 0.004),
        bands=(
            (32, 18, 0, 1.12, 0.0),
            (55, 26, 0, 1.05, 0.0),
            (142, 24, -6, 0.90, 0.0),
            (255, 24, -4, 0.95, 0.0),
        ),
    ),
    # ===================================================================== 电影
    Spec(
        id="teal_orange",
        name="电影青橙",
        group="电影",
        subtitle="冷影暖肤 · 经典电影对比",
        curve=C_FILM,
        wb=(1.02, 1.0, 0.98),
        sat=1.02,
        sat_high=0.94,
        shadow_tint=(-0.014, -0.020),
        high_tint=(0.020, 0.026),
        bands=(
            (55, 28, -4, 1.05, 0.005),  # 肤色暖橙
            (255, 24, -6, 1.05, -0.010),
            (142, 24, 8, 0.82, 0.0),  # 绿植压成青橄榄
        ),
    ),
    Spec(
        id="cinematic_blue",
        name="冷调夜蓝",
        group="电影",
        subtitle="夜景 · 深蓝低饱和",
        curve=_pts((0.0, 0.0), (0.25, 0.215), (0.5, 0.47), (0.75, 0.74), (1.0, 0.995)),
        wb=(0.96, 1.0, 1.06),
        sat=0.82,
        sat_high=0.9,
        shadow_tint=(-0.006, -0.022),
        high_tint=(-0.006, 0.006),
        bands=(
            (255, 26, -6, 0.95, -0.010),
            (55, 26, 0, 0.90, -0.005),
        ),
    ),
    Spec(
        id="matrix_green",
        name="黑客绿调",
        group="电影",
        subtitle="矩阵 · 冷绿高反差",
        curve=_pts((0.0, 0.0), (0.25, 0.20), (0.5, 0.48), (0.75, 0.80), (1.0, 1.0)),
        wb=(0.94, 1.03, 0.95),
        sat=0.90,
        sat_high=0.92,
        shadow_tint=(-0.012, 0.012),
        high_tint=(-0.006, 0.006),
        bands=(
            (142, 26, 0, 1.05, 0.0),
            (255, 26, 0, 0.75, -0.005),
            (32, 20, 8, 0.80, 0.0),  # 红色退成橙绿调
            (55, 26, 0, 0.85, 0.0),
        ),
    ),
    Spec(
        id="neon_night",
        name="霓虹夜色",
        group="电影",
        subtitle="蓝紫阴影 · 洋红高光",
        curve=_pts((0.0, 0.0), (0.25, 0.21), (0.5, 0.50), (0.75, 0.80), (1.0, 1.0)),
        wb=(0.99, 0.98, 1.06),
        sat=1.10,
        sat_high=0.96,
        shadow_tint=(0.006, -0.018),
        high_tint=(0.016, -0.006),
        bands=(
            (255, 24, 6, 1.10, 0.0),
            (330, 20, 0, 1.12, 0.0),
            (195, 20, 0, 1.05, 0.0),
            (55, 24, 0, 0.97, -0.005),
        ),
    ),
    Spec(
        id="dune_sand",
        name="沙丘沙金",
        group="电影",
        subtitle="暖沙 · 低饱和去蓝",
        curve=C_FADE,
        wb=(1.05, 1.0, 0.90),
        sat=0.84,
        sat_high=0.88,
        shadow_tint=(0.008, 0.008),
        high_tint=(0.010, 0.020),
        bands=(
            (255, 26, -4, 0.60, -0.005),  # 蓝几乎抽掉
            (142, 26, -12, 0.70, 0.0),  # 绿偏黄橄榄
            (55, 26, 0, 1.0, 0.010),
        ),
    ),
    Spec(
        id="wes_pastel",
        name="童话粉彩",
        group="电影",
        subtitle="粉彩 · 高亮低对比",
        curve=_pts((0.0, 0.055), (0.25, 0.30), (0.5, 0.57), (0.75, 0.81), (1.0, 0.975)),
        wb=(1.01, 1.0, 1.0),
        sat=0.88,
        sat_high=0.95,
        shadow_tint=(0.008, 0.004),
        high_tint=(0.008, 0.004),
        bands=(
            (142, 26, -10, 0.85, 0.010),
            (255, 24, -6, 0.85, 0.010),
            (32, 20, 0, 0.92, 0.010),
        ),
    ),
    Spec(
        id="eighties",
        name="八十年代",
        group="电影",
        subtitle="复古暖调 · 紫红暗部",
        curve=_pts((0.0, 0.02), (0.25, 0.225), (0.5, 0.50), (0.75, 0.79), (1.0, 0.985)),
        wb=(1.03, 1.0, 0.96),
        sat=1.0,
        sat_high=0.95,
        shadow_tint=(0.012, -0.006),
        high_tint=(0.008, 0.022),
        bands=(
            (55, 26, 0, 1.05, 0.008),
            (255, 24, -6, 0.90, 0.0),
            (142, 24, -8, 0.85, 0.0),
        ),
    ),
    # ===================================================================== 日系
    Spec(
        id="bright_airy",
        name="通透日系",
        group="日系",
        subtitle="通透 · 抬阴影奶白高光",
        curve=C_BRIGHT,
        wb=(0.99, 1.0, 1.01),
        sat=0.88,
        sat_high=0.90,
        shadow_tint=(-0.004, 0.004),
        high_tint=(0.003, 0.008),
        bands=(
            (255, 24, -4, 0.92, 0.015),
            (142, 24, 0, 0.85, 0.020),
            (55, 26, 0, 0.95, 0.015),
        ),
    ),
    Spec(
        id="seaside_blue",
        name="镰仓海风",
        group="日系",
        subtitle="海风 · 青蓝明亮低饱和",
        curve=C_BRIGHT,
        wb=(0.97, 1.005, 1.035),
        sat=0.86,
        sat_high=0.85,
        shadow_tint=(-0.010, 0.002),
        high_tint=(-0.004, 0.006),
        bands=(
            (255, 26, -10, 0.95, 0.012),
            (142, 24, 0, 0.80, 0.010),
            (55, 26, 0, 0.95, 0.012),
        ),
    ),
    Spec(
        id="forest_green",
        name="森林绿意",
        group="日系",
        subtitle="橄榄绿 · 低对比森系",
        curve=C_LOW,
        wb=(0.985, 1.005, 0.975),
        sat=0.84,
        sat_high=0.9,
        shadow_tint=(-0.004, 0.010),
        high_tint=(0.006, 0.012),
        bands=(
            (142, 26, -12, 0.80, -0.005),  # 绿偏黄橄榄
            (105, 18, 0, 0.90, 0.0),
            (255, 26, 0, 0.75, -0.010),
            (55, 24, 0, 0.95, 0.0),
        ),
    ),
    Spec(
        id="milk_white",
        name="牛奶白",
        group="日系",
        subtitle="极简高亮 · 奶白低饱和",
        curve=_pts((0.0, 0.075), (0.25, 0.30), (0.5, 0.56), (0.75, 0.80), (1.0, 0.965)),
        wb=(1.015, 1.0, 0.995),
        sat=0.78,
        sat_high=0.85,
        shadow_tint=(0.004, 0.006),
        high_tint=(0.004, 0.008),
        bands=(
            (255, 24, -4, 0.85, 0.010),
            (142, 24, -6, 0.80, 0.0),
            (55, 26, 0, 0.90, 0.015),
        ),
    ),
    Spec(
        id="plum_cream",
        name="梅子奶油",
        group="日系",
        subtitle="粉紫 · 奶油柔光",
        curve=_pts((0.0, 0.05), (0.25, 0.275), (0.5, 0.545), (0.75, 0.80), (1.0, 0.97)),
        wb=(1.015, 0.995, 1.02),
        sat=0.90,
        sat_high=0.92,
        shadow_tint=(0.012, -0.004),
        high_tint=(0.008, 0.004),
        bands=(
            (255, 24, 8, 0.90, 0.0),
            (32, 20, 0, 0.95, 0.010),
            (330, 20, 0, 1.05, 0.0),
            (142, 24, -10, 0.75, 0.0),
        ),
    ),
    # ===================================================================== 氛围
    Spec(
        id="sample_warm",
        name="温暖日常",
        group="氛围",
        subtitle="暖阳 · 温柔日常",
        curve=_pts((0.0, 0.01), (0.25, 0.245), (0.5, 0.515), (0.75, 0.785), (1.0, 0.99)),
        wb=(1.04, 1.0, 0.955),
        sat=1.04,
        sat_high=0.93,
        shadow_tint=(0.004, 0.006),
        high_tint=(0.008, 0.022),
        bands=(
            (55, 26, 0, 1.05, 0.008),
            (255, 24, -5, 0.95, 0.0),
            (142, 24, -6, 0.85, 0.0),
        ),
    ),
    Spec(
        id="hk_retro",
        name="港风复古",
        group="氛围",
        subtitle="港风 · 褪色暖黄绿",
        curve=_pts((0.0, 0.06), (0.25, 0.28), (0.5, 0.53), (0.75, 0.77), (1.0, 0.93)),
        wb=(1.04, 1.0, 0.93),
        sat=1.0,
        sat_high=0.93,
        shadow_tint=(-0.006, 0.008),
        high_tint=(0.010, 0.020),
        bands=(
            (32, 20, -2, 1.08, 0.0),
            (142, 24, -8, 0.90, 0.0),
            (255, 24, -4, 0.85, 0.0),
            (55, 26, 0, 1.03, 0.008),
        ),
    ),
    Spec(
        id="dusty_blue",
        name="雾霾蓝",
        group="氛围",
        subtitle="灰蓝 · 低饱和冷静",
        curve=_pts((0.0, 0.045), (0.25, 0.26), (0.5, 0.52), (0.75, 0.765), (1.0, 0.955)),
        wb=(0.965, 0.995, 1.04),
        sat=0.72,
        sat_high=0.86,
        shadow_tint=(-0.006, 0.004),
        high_tint=(-0.002, 0.008),
        bands=(
            (255, 26, -4, 0.85, 0.005),
            (55, 24, 0, 0.85, 0.005),
        ),
    ),
    Spec(
        id="sunset_orange",
        name="日落暖橘",
        group="氛围",
        subtitle="日落 · 橙粉金光",
        curve=_pts((0.0, 0.015), (0.25, 0.235), (0.5, 0.51), (0.75, 0.79), (1.0, 0.98)),
        wb=(1.05, 1.0, 0.94),
        sat=1.06,
        sat_high=0.94,
        shadow_tint=(0.012, 0.002),
        high_tint=(0.014, 0.020),
        bands=(
            (55, 26, 0, 1.08, 0.008),
            (32, 18, 0, 1.05, 0.0),
            (255, 24, 4, 0.90, -0.005),
            (105, 18, 0, 1.05, 0.0),
        ),
    ),
    # ===================================================================== 黑白
    Spec(
        id="bw_contrast",
        name="高反差黑白",
        group="黑白",
        subtitle="Tri-X · 强反差银盐",
        mono=True,
        mix=(0.32, 0.55, 0.13),
        curve=_pts((0.0, 0.0), (0.25, 0.205), (0.5, 0.50), (0.75, 0.805), (1.0, 1.0)),
        shadow_tint=(0.0, 0.001),
        high_tint=(0.0, 0.004),
    ),
    Spec(
        id="bw_soft",
        name="柔和银盐",
        group="黑白",
        subtitle="HP5 · 柔和细腻灰阶",
        mono=True,
        mix=(0.34, 0.52, 0.14),
        curve=_pts((0.0, 0.03), (0.25, 0.25), (0.5, 0.51), (0.75, 0.755), (1.0, 0.96)),
        shadow_tint=(0.0, 0.004),
        high_tint=(0.004, 0.010),
    ),
    Spec(
        id="bw_selenium",
        name="硒调暖黑",
        group="黑白",
        subtitle="硒调 · 紫棕暖黑",
        mono=True,
        mix=(0.36, 0.50, 0.14),
        curve=_pts((0.0, 0.01), (0.25, 0.235), (0.5, 0.51), (0.75, 0.80), (1.0, 0.98)),
        shadow_tint=(0.002, -0.002),
        high_tint=(0.008, 0.016),
    ),
    Spec(
        id="bw_cyan",
        name="蓝晒黑白",
        group="黑白",
        subtitle="蓝晒 · 普鲁士蓝",
        mono=True,
        mix=(0.30, 0.55, 0.15),
        curve=_pts((0.0, 0.005), (0.25, 0.23), (0.5, 0.51), (0.75, 0.80), (1.0, 0.98)),
        shadow_tint=(-0.004, -0.014),
        high_tint=(-0.018, -0.045),
    ),
]


# ---------------------------------------------------------------------------
# 色彩数学
# ---------------------------------------------------------------------------

RGB_TO_LMS = np.array(
    [
        [0.4122214708, 0.5363325363, 0.0514459929],
        [0.2119034982, 0.6806995451, 0.1073969566],
        [0.0883024619, 0.2817188376, 0.6299787005],
    ]
)
LMS_TO_OKLAB = np.array(
    [
        [0.2104542553, 0.7936177850, -0.0040720468],
        [1.9779984951, -2.4285922050, 0.4505937099],
        [0.0259040371, 0.7827717662, -0.8086757660],
    ]
)
OKLAB_TO_LMS = np.linalg.inv(LMS_TO_OKLAB)
LMS_TO_RGB = np.linalg.inv(RGB_TO_LMS)


def srgb_to_linear(x: np.ndarray) -> np.ndarray:
    return np.where(x <= 0.04045, x / 12.92, np.power((x + 0.055) / 1.055, 2.4))


def linear_to_srgb(x: np.ndarray) -> np.ndarray:
    x = np.clip(x, 0.0, 1.0)
    return np.where(x <= 0.0031308, x * 12.92, 1.055 * np.power(x, 1.0 / 2.4) - 0.055)


def linear_to_oklab(rgb: np.ndarray) -> np.ndarray:
    return (np.cbrt(rgb @ RGB_TO_LMS.T)) @ LMS_TO_OKLAB.T


def oklab_to_linear(lab: np.ndarray) -> np.ndarray:
    return ((lab @ OKLAB_TO_LMS.T) ** 3) @ LMS_TO_RGB.T


def smoothstep(e0: float, e1: float, x):
    t = np.clip((x - e0) / (e1 - e0), 0.0, 1.0)
    return t * t * (3.0 - 2.0 * t)


def sample_curve(pts, count: int = 2049):
    """把控制点插值为稠密采样表（单调三次 Hermite / Fritsch–Carlson，保证不过冲）。"""
    xs = np.array([p[0] for p in pts], dtype=np.float64)
    ys = np.array([p[1] for p in pts], dtype=np.float64)
    h = np.diff(xs)
    slope = np.diff(ys) / h
    tangents = np.zeros_like(ys)
    tangents[0] = slope[0]
    tangents[-1] = slope[-1]
    for i in range(1, len(xs) - 1):
        if slope[i - 1] * slope[i] <= 0:
            tangents[i] = 0.0
        else:
            w1 = 2 * h[i] + h[i - 1]
            w2 = h[i] + 2 * h[i - 1]
            tangents[i] = (w1 + w2) / (w1 / slope[i - 1] + w2 / slope[i])

    grid = np.linspace(0.0, 1.0, count)
    idx = np.clip(np.searchsorted(xs, grid, side="right") - 1, 0, len(xs) - 2)
    hs = xs[idx + 1] - xs[idx]
    t = (grid - xs[idx]) / hs
    h00 = 2 * t**3 - 3 * t**2 + 1
    h10 = t**3 - 2 * t**2 + t
    h01 = -2 * t**3 + 3 * t**2
    h11 = t**3 - t**2
    values = h00 * ys[idx] + h10 * hs * tangents[idx] + h01 * ys[idx + 1] + h11 * hs * tangents[idx + 1]
    return grid, values


# ---------------------------------------------------------------------------
# 核心映射
# ---------------------------------------------------------------------------


def _tone(l_grid, curve_grid, curve_values, lift: float, fade: float):
    shaped = np.interp(l_grid, curve_grid, curve_values)
    return lift + shaped * (1.0 - lift - fade)


def map_rgb(rgb: np.ndarray, spec: Spec) -> np.ndarray:
    """输入 sRGB 0..1 (N,3)，输出变换后的 sRGB 0..1 (N,3)。"""
    lin = srgb_to_linear(rgb)
    curve_grid, curve_values = sample_curve(spec.curve)

    if spec.mono:
        mix = np.array(spec.mix, dtype=np.float64)
        mix = mix / mix.sum()
        y = np.clip(lin @ mix, 0.0, 1.0)
        l_in = np.cbrt(y)  # 灰阶的 OKLab L 恰为 cbrt(Y)
        l_out = np.clip(_tone(l_in, curve_grid, curve_values, spec.lift, spec.fade), 0.0, 1.0)
        ws = (1.0 - l_out) ** spec.tint_gamma
        wh = l_out**spec.tint_gamma
        a = spec.shadow_tint[0] * ws + spec.high_tint[0] * wh
        b = spec.shadow_tint[1] * ws + spec.high_tint[1] * wh
        lab = np.stack([l_out, a, b], axis=-1)
    else:
        lin = np.clip(lin * np.array(spec.wb, dtype=np.float64), 0.0, 8.0)
        lab = linear_to_oklab(lin)
        l = lab[:, 0].copy()
        a = lab[:, 1].copy()
        b = lab[:, 2].copy()
        chroma = np.hypot(a, b)
        hue = np.arctan2(b, a)

        # 1) 分色相带调整：用色度门限避免灰/近白区域被色相带误伤
        band_gate = smoothstep(0.010, 0.045, chroma)
        for center, width, hue_shift, sat_mul, lum_add in spec.bands:
            delta = np.arctan2(np.sin(hue - math.radians(center)), np.cos(hue - math.radians(center)))
            weight = np.exp(-0.5 * (delta / math.radians(width)) ** 2) * band_gate
            hue = hue + math.radians(hue_shift) * weight
            chroma = chroma * (1.0 + (sat_mul - 1.0) * weight)
            l = l + lum_add * weight

        # 2) 整体饱和度（高光滚降去饱和、阴影可单独调整）
        sat_factor = spec.sat * (
            1.0
            + (spec.sat_high - 1.0) * smoothstep(0.72, 1.0, l)
            + (spec.sat_shadow - 1.0) * (1.0 - smoothstep(0.0, 0.35, l))
        )
        chroma = np.maximum(chroma * sat_factor, 0.0)

        # 3) 影调曲线
        l = np.clip(_tone(l, curve_grid, curve_values, spec.lift, spec.fade), 0.0, 1.0)

        # 4) 分离染色
        ws = (1.0 - l) ** spec.tint_gamma
        wh = l**spec.tint_gamma
        a = np.cos(hue) * chroma + spec.shadow_tint[0] * ws + spec.high_tint[0] * wh
        b = np.sin(hue) * chroma + spec.shadow_tint[1] * ws + spec.high_tint[1] * wh
        lab = np.stack([l, a, b], axis=-1)

    # 5) 色域映射：只收缩彩度（保持 L 与色相），避免硬裁剪造成偏色
    a = lab[:, 1].copy()
    b = lab[:, 2].copy()
    l = lab[:, 0]
    lin_out = oklab_to_linear(np.stack([l, a, b], axis=-1))
    for _ in range(18):
        bad = (lin_out.min(axis=1) < -1e-5) | (lin_out.max(axis=1) > 1.0 + 1e-5)
        if not bad.any():
            break
        a[bad] *= 0.86
        b[bad] *= 0.86
        lin_out = oklab_to_linear(np.stack([l, a, b], axis=-1))
    return linear_to_srgb(np.clip(lin_out, 0.0, 1.0))


def build_table(spec: Spec, size: int = LUT_SIZE) -> np.ndarray:
    """生成形状为 (size, size, size, 3) 的 LUT 数据（index 顺序：[b, g, r]，r 变化最快）。"""
    grid = np.linspace(0.0, 1.0, size)
    bb, gg, rr = np.meshgrid(grid, grid, grid, indexing="ij")
    inputs = np.stack([rr, gg, bb], axis=-1).reshape(-1, 3)
    outputs = map_rgb(inputs, spec)
    return outputs.reshape(size, size, size, 3)


# ---------------------------------------------------------------------------
# 写文件
# ---------------------------------------------------------------------------


def write_cube(spec: Spec, table: np.ndarray, path: str, size: int = LUT_SIZE) -> None:
    lines = [
        f'TITLE "{spec.name}"',
        f"# 内置风格 LUT（通用影调算法在 OKLab 空间合成，可自由使用；非任何厂商的官方 LUT）",
        f"# {spec.subtitle}",
        f"# 由 tools/generate_luts.py 生成，请勿手改",
        f"LUT_3D_SIZE {size}",
        "DOMAIN_MIN 0.0 0.0 0.0",
        "DOMAIN_MAX 1.0 1.0 1.0",
        "",
    ]
    flat = table.reshape(-1, 3)
    lines.extend(f"{r:.6f} {g:.6f} {b:.6f}" for r, g, b in flat)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(lines))
        f.write("\n")


def _kt(value: str) -> str:
    return json.dumps(value, ensure_ascii=False)


def render_kotlin(specs) -> str:
    groups = []
    for spec in specs:
        if spec.group not in groups:
            groups.append(spec.group)
    rows = "\n".join(
        f'        Preset(\n'
        f'            id = {_kt(spec.id)},\n'
        f'            name = {_kt(spec.name)},\n'
        f'            group = {_kt(spec.group)},\n'
        f'            subtitle = {_kt(spec.subtitle)},\n'
        f'            assetPath = {_kt("luts/" + spec.id + ".cube")}\n'
        f'        ),'
        for spec in specs
    )
    group_list = ", ".join(_kt(g) for g in groups)
    return f"""package com.example.lutdemo.core.lut

/**
 * 内置风格 LUT 清单。
 *
 * 本文件由 `tools/generate_luts.py` 自动生成，请勿手改：
 * 新增 / 调整风格请修改脚本里的 `LUTS`，然后重新运行脚本。
 *
 * 所有 `.cube` 都在 `assets/luts/` 下，由通用影调算法在 OKLab 色彩空间合成
 * （非任何厂商的官方 LUT），首次使用时复制到应用私有目录。
 */
object BuiltInLuts {{

    /** 一个内置风格 */
    data class Preset(
        val id: String,
        val name: String,
        /** 分类：胶片 / 电影 / 日系 / 氛围 / 黑白 */
        val group: String,
        /** 一句话风格说明 */
        val subtitle: String,
        /** assets 内路径 */
        val assetPath: String
    )

    /** 分类显示顺序 */
    val GROUPS: List<String> = listOf({group_list})

    /**
     * 内容版本：重新生成 LUT 后自增。
     * 应用启动时会比对此版本，旧版本残留在私有目录里的文件会被覆盖刷新。
     */
    const val VERSION = {CATALOG_VERSION}

    val ALL: List<Preset> = listOf(
{rows}
    )

    /** 按 id 查（AI 返回的 lut 字段、内置配方用它映射） */
    fun byId(id: String?): Preset? =
        ALL.firstOrNull {{ it.id.equals(id, ignoreCase = true) }}

    /** 按资源文件名（如 `fuji_classic.cube`）查，用于把 lutPath 显示成中文名 */
    fun byFileName(fileName: String?): Preset? =
        ALL.firstOrNull {{ it.assetPath.substringAfterLast('/') == fileName }}
}}
"""


# ---------------------------------------------------------------------------
# 自检 / CLI
# ---------------------------------------------------------------------------


def validate(specs) -> None:
    ids = [s.id for s in specs]
    assert len(ids) == len(set(ids)), "LUT id 不能重复"
    for s in specs:
        assert s.name and s.subtitle and s.group, f"{s.id} 缺少名称 / 说明 / 分类"
        assert 0.0 <= s.lift < 0.3 and 0.0 <= s.fade < 0.3, f"{s.id} 抬升 / 褪色过大"
        xs = [p[0] for p in s.curve]
        ys = [p[1] for p in s.curve]
        assert xs[0] == 0.0 and xs[-1] == 1.0, f"{s.id} 曲线必须覆盖 0..1"
        assert all(xs[i] < xs[i + 1] for i in range(len(xs) - 1)), f"{s.id} 曲线 x 必须递增"
        assert all(0.0 <= y <= 1.0 for y in ys), f"{s.id} 曲线 y 必须在 0..1"
        for band in s.bands:
            center, width, _, _, _ = band
            assert 0 <= center < 360 and 0 < width <= 90, f"{s.id} 色相带参数异常：{band}"
        if s.mono:
            assert len(s.mix) == 3 and sum(s.mix) > 0, f"{s.id} 通道混合非法"


def report(specs, tables) -> None:
    """打印每个风格对关键颜色的映射，方便人工核对是否有脏色 / 过曝。"""
    probes = {
        "黑": (0.0, 0.0, 0.0),
        "灰25": (0.25, 0.25, 0.25),
        "灰50": (0.5, 0.5, 0.5),
        "灰75": (0.75, 0.75, 0.75),
        "白": (1.0, 1.0, 1.0),
        "肤色": (0.78, 0.60, 0.50),
        "天空": (0.35, 0.55, 0.85),
        "绿叶": (0.30, 0.55, 0.25),
        "暖光": (0.95, 0.75, 0.45),
    }
    print(f"{'id':<16}{'name':<10}" + "".join(f"{k:<18}" for k in probes))
    for spec, table in zip(specs, tables):
        size = table.shape[0]
        cells = []
        for key, (r, g, b) in probes.items():
            idx = [
                min(size - 1, round(b * (size - 1))),
                min(size - 1, round(g * (size - 1))),
                min(size - 1, round(r * (size - 1))),
            ]
            out = table[idx[0], idx[1], idx[2]]
            cells.append("%.2f %.2f %.2f  " % tuple(out))
        print(f"{spec.id:<16}{spec.name:<10}" + "".join(f"{c:<18}" for c in cells))


def main() -> int:
    parser = argparse.ArgumentParser(description="生成内置 3D LUT (.cube) 与 BuiltInLuts.kt")
    parser.add_argument("--check", action="store_true", help="只检查生成结果是否与仓库一致")
    parser.add_argument("--report", action="store_true", help="打印关键颜色的映射结果")
    args = parser.parse_args()

    validate(LUTS)
    tables = [build_table(spec) for spec in LUTS]

    if args.check:
        changed = []
        for spec, table in zip(LUTS, tables):
            path = os.path.join(ASSETS_DIR, spec.id + ".cube")
            tmp = path + ".tmp"
            write_cube(spec, table, tmp)
            with open(tmp, "r", encoding="utf-8") as f:
                expected = f.read()
            os.remove(tmp)
            actual = open(path, "r", encoding="utf-8").read() if os.path.exists(path) else None
            if actual != expected:
                changed.append(spec.id + ".cube")
        kotlin_path = KOTLIN_FILE
        kotlin_expected = render_kotlin(LUTS)
        kotlin_actual = open(kotlin_path, "r", encoding="utf-8").read() if os.path.exists(kotlin_path) else None
        if kotlin_actual != kotlin_expected:
            changed.append("BuiltInLuts.kt")
        if changed:
            print("与生成结果不一致：" + ", ".join(changed))
            return 1
        print(f"OK：{len(LUTS)} 个 LUT 与 BuiltInLuts.kt 均为最新")
        return 0

    os.makedirs(ASSETS_DIR, exist_ok=True)
    wanted = {spec.id + ".cube" for spec in LUTS}
    for name in sorted(os.listdir(ASSETS_DIR)):
        if name.endswith(".cube") and name not in wanted:
            os.remove(os.path.join(ASSETS_DIR, name))
            print("删除过期文件：" + name)

    for spec, table in zip(LUTS, tables):
        write_cube(spec, table, os.path.join(ASSETS_DIR, spec.id + ".cube"))
    with open(KOTLIN_FILE, "w", encoding="utf-8", newline="\n") as f:
        f.write(render_kotlin(LUTS))

    print(f"已生成 {len(LUTS)} 个 LUT（{LUT_SIZE}³）与 BuiltInLuts.kt，版本 {CATALOG_VERSION}")
    if args.report:
        report(LUTS, tables)
    return 0


if __name__ == "__main__":
    sys.exit(main())
