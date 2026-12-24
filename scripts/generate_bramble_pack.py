#!/usr/bin/env python3
"""
Powered by ALWAYS POSSIBLE
Original floating pet pack generator & verifier for "Bramble" (LivingPet Floated Mode).
Generates manifest.json, rig_spec.json, lines.json, pack.json, 10 state SVG files (viewBox="0 0 260 260"),
16x16 pixel-grid sprites, and VERIFICATION.md, and mirrors assets into app/src/main/assets/floating_packs/bramble/.
Zero external dependencies (Python 3 stdlib only).
"""

from __future__ import annotations

import argparse
import hashlib
import json
import math
import shutil
import sys
from pathlib import Path
from typing import Dict, List, Tuple


PALETTE = {
    "ink": "#131A22",
    "quill_base": "#3A5442",
    "quill_deep": "#273B2D",
    "quill_tip": "#6FF7C8",
    "coat": "#6E4B3A",
    "face_cream": "#F5EAD6",
    "ear_inner": "#D99B66",
    "blush": "#FF7A9E",
    "eye_glint": "#FFFFFF",
    "dark_backdrop": "#0A0E17",
    "light_backdrop": "#F4F7FA",
    "bubble_bg": "#101724",
    "bubble_text": "#F4F8FF",
}

CANVAS_SIZE = 260
SCALE = CANVAS_SIZE / 128.0
BUBBLE_OFFSET_DP = 24.0
BUBBLE_ANCHOR_Y = 16.0
SAFE_MIN_X = 28.0
SAFE_MAX_X = 232.0
SAFE_MIN_Y = 52.0
SAFE_MAX_Y = 232.0


def hex_to_rgb(hex_color: str) -> Tuple[float, float, float]:
    h = hex_color.lstrip("#")
    return tuple(int(h[i : i + 2], 16) / 255.0 for i in (0, 2, 4))  # type: ignore[return-value]


def relative_luminance(hex_color: str) -> float:
    def lin(c: float) -> float:
        return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4

    r, g, b = hex_to_rgb(hex_color)
    return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)


def contrast_ratio(c1: str, c2: str) -> float:
    l1 = relative_luminance(c1)
    l2 = relative_luminance(c2)
    hi, lo = max(l1, l2), min(l1, l2)
    return round((hi + 0.05) / (lo + 0.05), 2)


STATES: List[Dict] = [
    {
        "key": "idle",
        "label": "Idle",
        "livingPetEmotion": "IDLE",
        "priority": 10,
        "blendMs": 320,
        "ttlMs": 0,
        "accent": "#6FF7C8",
        "statusLine": "Moss steady, paws warm.",
        "altLines": ["Moss steady, paws warm.", "Listening to the canopy."],
        "motionCurve": {
            "easing": "smoothstep",
            "durationMs": 2200,
            "loop": True,
            "bobAmplitudePx": 6.0,
            "tiltDegrees": 0.0,
            "squashX": 1.02,
            "squashY": 0.98,
            "phaseHz": 0.45,
            "quillShimmerHz": 0.9,
        },
        "pose": {
            "dx": 0.0,
            "dy": 4.0,
            "tilt": 0.0,
            "eyeStyle": "open",
            "mouth": "smile",
            "pawMode": "rest",
            "quillFlare": 0.0,
            "prop": "sprout",
        },
        "grid": [
            "................",
            "......mmmm......",
            "....mmqqqqmm....",
            "...mqqqqqqqqm...",
            "..mqqqbbbbqqqm..",
            "..oqqbffffbqqo..",
            "..oqbfeffefbbo..",
            "..oqbfwffwfbbo..",
            "..oqbcfeeffcbo..",
            "..oobffffffboo..",
            "...obbbffbbbo...",
            "...oobbffbboo...",
            "....oo....oo....",
            "....oo....oo....",
            "................",
            "................",
        ],
    },
    {
        "key": "thinking",
        "label": "Thinking",
        "livingPetEmotion": "IDLE",
        "priority": 35,
        "blendMs": 260,
        "ttlMs": 3200,
        "accent": "#4AE3FF",
        "statusLine": "Sniffing out a clue...",
        "altLines": ["Sniffing out a clue...", "Tracing moss trails..."],
        "motionCurve": {
            "easing": "easeInOutSine",
            "durationMs": 1600,
            "loop": True,
            "bobAmplitudePx": 9.0,
            "tiltDegrees": 6.0,
            "squashX": 0.99,
            "squashY": 1.01,
            "phaseHz": 0.65,
            "quillShimmerHz": 1.3,
        },
        "pose": {
            "dx": 2.0,
            "dy": 2.0,
            "tilt": 6.0,
            "eyeStyle": "lookUp",
            "mouth": "curious",
            "pawMode": "chin",
            "quillFlare": 1.0,
            "prop": "thoughtDots",
        },
        "grid": [
            "................",
            "..........a..a..",
            "......mmmm......",
            "....mmqqqqmm....",
            "...mqqbbbbqqm...",
            "..oqqbffffbqqo..",
            "..oqbfweefwbqo..",
            "..oqbffffffbqo..",
            "..oqbcfeeffcbo..",
            "..oobffbbffboo..",
            "...obbbofbbbo...",
            "....oobffbbo....",
            ".....oo..oo.....",
            "................",
            "................",
            "................",
        ],
    },
    {
        "key": "working",
        "label": "Working",
        "livingPetEmotion": "CHARGING",
        "priority": 50,
        "blendMs": 220,
        "ttlMs": 0,
        "accent": "#47E5A8",
        "statusLine": "Trimming twigs & tasks.",
        "altLines": ["Trimming twigs & tasks.", "Charging up green roots."],
        "motionCurve": {
            "easing": "snappyPulse",
            "durationMs": 750,
            "loop": True,
            "bobAmplitudePx": 10.0,
            "tiltDegrees": -4.0,
            "squashX": 1.05,
            "squashY": 0.95,
            "phaseHz": 1.35,
            "quillShimmerHz": 2.7,
        },
        "pose": {
            "dx": -3.0,
            "dy": 3.0,
            "tilt": -4.0,
            "eyeStyle": "focused",
            "mouth": "determined",
            "pawMode": "busy",
            "quillFlare": 4.0,
            "prop": "sparkArc",
        },
        "grid": [
            "................",
            "....a......a....",
            "...ammmmmmmma...",
            "..mqqqqqqqqqqm..",
            "..oqbbbbbbbbqo..",
            "..oqbfeffefbbo..",
            "..oqbfwffwfbbo..",
            "..oobcffffcboo..",
            "...obbfeeffbo...",
            "..oobffffffboo..",
            "..oobbffffbboo..",
            "...oo..oo..oo...",
            "...oo......oo...",
            "................",
            "................",
            "................",
        ],
    },
    {
        "key": "notification",
        "label": "Waiting for You",
        "livingPetEmotion": "LOW_BATTERY",
        "priority": 60,
        "blendMs": 200,
        "ttlMs": 4000,
        "accent": "#FFD166",
        "statusLine": "Psst—ready when you are!",
        "altLines": ["Psst—ready when you are!", "Low mist—ping me soon."],
        "motionCurve": {
            "easing": "attentionBob",
            "durationMs": 1100,
            "loop": True,
            "bobAmplitudePx": 12.0,
            "tiltDegrees": -3.0,
            "squashX": 0.97,
            "squashY": 1.04,
            "phaseHz": 0.95,
            "quillShimmerHz": 1.9,
        },
        "pose": {
            "dx": 0.0,
            "dy": 1.0,
            "tilt": -3.0,
            "eyeStyle": "wide",
            "mouth": "smile",
            "pawMode": "waveRight",
            "quillFlare": 2.0,
            "prop": "lantern",
        },
        "grid": [
            "................",
            "..........aa....",
            "......mmmm......",
            "....mmqqqqmm....",
            "...mqqbbbbqqm...",
            "..oqqbffffbqqo..",
            "..oqbfeffefbbo..",
            "..oqbfwffwfbbo..",
            "..oqbcfeeffcbo..",
            "..oobffffffbooa.",
            "...obbbffbbboo..",
            "....oobbffbbo...",
            ".....oo..oo.....",
            ".....oo..oo.....",
            "................",
            "................",
        ],
    },
    {
        "key": "attention",
        "label": "Done",
        "livingPetEmotion": "PAT",
        "priority": 65,
        "blendMs": 180,
        "ttlMs": 2800,
        "accent": "#FFE066",
        "statusLine": "All done, sprout clean!",
        "altLines": ["All done, sprout clean!", "Task tucked neatly away!"],
        "motionCurve": {
            "easing": "springHop",
            "durationMs": 900,
            "loop": True,
            "bobAmplitudePx": 12.0,
            "tiltDegrees": 0.0,
            "squashX": 0.94,
            "squashY": 1.08,
            "phaseHz": 1.15,
            "quillShimmerHz": 2.3,
        },
        "pose": {
            "dx": 0.0,
            "dy": 1.0,
            "tilt": 0.0,
            "eyeStyle": "happy",
            "mouth": "cheer",
            "pawMode": "cheerBoth",
            "quillFlare": 3.0,
            "prop": "crownLeaf",
        },
        "grid": [
            "................",
            "....a..aa..a....",
            ".....mmqqmm.....",
            "...mmqqqqqqmm...",
            "..oqqbbbbbbqqo..",
            "..oqbffffffbbo..",
            "..oqbfeffefbbo..",
            "..oobcffffcboo..",
            "..oobbfeefbboo..",
            "...o.bffffb.o...",
            "...oobbbffboo...",
            ".....oo..oo.....",
            "....oo....oo....",
            "................",
            "................",
            "................",
        ],
    },
    {
        "key": "error",
        "label": "Snagged",
        "livingPetEmotion": "ALERT",
        "priority": 90,
        "blendMs": 140,
        "ttlMs": 3000,
        "accent": "#FF5C7C",
        "statusLine": "Oof—snagged on a thorn.",
        "altLines": ["Oof—snagged on a thorn.", "Warming up—need a breather!"],
        "motionCurve": {
            "easing": "dampedShake",
            "durationMs": 520,
            "loop": True,
            "bobAmplitudePx": 5.0,
            "tiltDegrees": -8.0,
            "squashX": 1.07,
            "squashY": 0.93,
            "phaseHz": 2.4,
            "quillShimmerHz": 3.6,
        },
        "pose": {
            "dx": 0.0,
            "dy": 6.0,
            "tilt": -8.0,
            "eyeStyle": "xEyes",
            "mouth": "wavy",
            "pawMode": "guard",
            "quillFlare": 7.0,
            "prop": "thornBang",
        },
        "grid": [
            "................",
            "...a........a...",
            "..ammmqqqqmmma..",
            "..mqqqqqqqqqqm..",
            ".mqqqbbbbbbqqqm.",
            "..oqbfebbefbqo..",
            "..oqbbfeeffbbo..",
            "..oqbfeffefbbo..",
            "..oobffffffboo..",
            "...obbbeebbbo...",
            "...oobbffbboo...",
            "....oo....oo....",
            "................",
            "................",
            "................",
            "................",
        ],
    },
    {
        "key": "sleeping",
        "label": "Sleeping",
        "livingPetEmotion": "SLEEP",
        "priority": 100,
        "blendMs": 420,
        "ttlMs": 0,
        "accent": "#8BA8FF",
        "statusLine": "Curled in soft moss...",
        "altLines": ["Curled in soft moss...", "Dozing under quiet leaves..."],
        "motionCurve": {
            "easing": "slowSineSlumber",
            "durationMs": 3200,
            "loop": True,
            "bobAmplitudePx": 3.0,
            "tiltDegrees": 3.0,
            "squashX": 1.04,
            "squashY": 0.95,
            "phaseHz": 0.30,
            "quillShimmerHz": 0.4,
        },
        "pose": {
            "dx": 0.0,
            "dy": 8.0,
            "tilt": 3.0,
            "eyeStyle": "closed",
            "mouth": "sleepO",
            "pawMode": "tucked",
            "quillFlare": -2.0,
            "prop": "sleepZ",
        },
        "grid": [
            "................",
            "..........aa....",
            "...........a....",
            ".........aa.....",
            ".....mmmmmm.....",
            "...mmqqqqqqmm...",
            "..mqqqbbbbqqqm..",
            "..oqqbffffbqqo..",
            "..oqbfeeffebbo..",
            "..oqbffffffbbo..",
            "..oobbbffbbboo..",
            "...ooobbbbooo...",
            "....oooooooo....",
            "................",
            "................",
            "................",
        ],
    },
    {
        "key": "tapLeft",
        "label": "Tap Left",
        "livingPetEmotion": "PAT",
        "priority": 75,
        "blendMs": 140,
        "ttlMs": 1400,
        "accent": "#FF7AC6",
        "statusLine": "Whoa—gentle left boop!",
        "altLines": ["Whoa—gentle left boop!", "Left-quill tilt check!"],
        "motionCurve": {
            "easing": "elasticRecoil",
            "durationMs": 420,
            "loop": False,
            "bobAmplitudePx": 8.0,
            "tiltDegrees": 9.0,
            "squashX": 0.95,
            "squashY": 1.05,
            "phaseHz": 2.1,
            "quillShimmerHz": 2.8,
        },
        "pose": {
            "dx": 9.0,
            "dy": 2.0,
            "tilt": 9.0,
            "eyeStyle": "winkLeft",
            "mouth": "surprise",
            "pawMode": "recoilRight",
            "quillFlare": 2.4,
            "prop": "sparkLeft",
        },
        "grid": [
            "................",
            ".......mmmm.....",
            ".....mmqqqqmm...",
            "..a.mqqbbbbqqm..",
            ".a..oqqbffffbqqo",
            "....oqbfeeffwbo.",
            "....oqbffffffbo.",
            "....oqbcfeeffbo.",
            "....oobffffffbo.",
            ".....obbbffbbo..",
            ".....oobbffboo..",
            "......oo..oo....",
            "......oo..oo....",
            "................",
            "................",
            "................",
        ],
    },
    {
        "key": "tapRight",
        "label": "Tap Right",
        "livingPetEmotion": "PAT",
        "priority": 75,
        "blendMs": 140,
        "ttlMs": 1400,
        "accent": "#7AD7FF",
        "statusLine": "Right-ear scritch accepted!",
        "altLines": ["Right-ear scritch accepted!", "Warm scritches received!"],
        "motionCurve": {
            "easing": "elasticRecoil",
            "durationMs": 420,
            "loop": False,
            "bobAmplitudePx": 8.0,
            "tiltDegrees": -9.0,
            "squashX": 0.95,
            "squashY": 1.05,
            "phaseHz": 2.1,
            "quillShimmerHz": 2.8,
        },
        "pose": {
            "dx": -9.0,
            "dy": 2.0,
            "tilt": -9.0,
            "eyeStyle": "winkRight",
            "mouth": "smile",
            "pawMode": "recoilLeft",
            "quillFlare": 2.4,
            "prop": "sparkRight",
        },
        "grid": [
            "................",
            "....mmmm........",
            "..mmqqqqmm......",
            ".mqqbbbbqqm..a..",
            "oqqbffffbqqo..a.",
            ".obwffeefbqo....",
            ".obffffffbqo....",
            ".obffeefcbqo....",
            ".obffffffboo....",
            "..obbfbbboo.....",
            "..oobffbboo.....",
            "....oo..oo......",
            "....oo..oo......",
            "................",
            "................",
            "................",
        ],
    },
    {
        "key": "tickle",
        "label": "Tickle",
        "livingPetEmotion": "PAT",
        "priority": 80,
        "blendMs": 150,
        "ttlMs": 1800,
        "accent": "#6FF7C8",
        "statusLine": "Haha—my quills are ticklish!",
        "altLines": ["Haha—my quills are ticklish!", "Giggle alert in the moss!"],
        "motionCurve": {
            "easing": "flutterGiggle",
            "durationMs": 620,
            "loop": True,
            "bobAmplitudePx": 14.0,
            "tiltDegrees": 7.5,
            "squashX": 1.08,
            "squashY": 0.92,
            "phaseHz": 1.85,
            "quillShimmerHz": 3.4,
        },
        "pose": {
            "dx": 0.0,
            "dy": -2.0,
            "tilt": 7.5,
            "eyeStyle": "happy",
            "mouth": "laugh",
            "pawMode": "flutter",
            "quillFlare": 4.4,
            "prop": "starNotes",
        },
        "grid": [
            "................",
            "..a..........a..",
            ".....mmmmmm.....",
            "...mmqqqqqqmm...",
            "..mqqqbbbbqqqm..",
            "..oqqbffffbqqo..",
            "..oqbfeffefbbo..",
            "..oobcffffcboo..",
            "..oobbfeeffboo..",
            "..a.oobffbbo..a.",
            "....oo....oo....",
            "...oo......oo...",
            "................",
            "................",
            "................",
            "................",
        ],
    },
]


def _normalize_grid(rows: List[str]) -> List[str]:
    out = []
    for r in rows[:16]:
        fixed = (r + "." * 16)[:16]
        fixed = "." + fixed[1:15] + "."
        out.append(fixed)
    while len(out) < 16:
        out.append("................")
    return out


def _transform_point(px: float, py: float, cx: float, cy: float, dx: float, dy: float, tilt_deg: float) -> Tuple[float, float]:
    rad = math.radians(tilt_deg)
    rx = px - cx
    ry = py - cy
    tx = cx + dx + rx * math.cos(rad) - ry * math.sin(rad)
    ty = cy + dy + rx * math.sin(rad) + ry * math.cos(rad)
    return tx, ty


def _s(v: float) -> float:
    return v * SCALE


def build_state_svg(state: Dict) -> Tuple[str, Dict[str, float]]:
    """
    Build a layered 260x260 SVG sprite (viewBox="0 0 260 260") for `state`
    and compute conservative world-space bounds taking tilt and bob into account.
    """
    accent = state["accent"]
    pose = state["pose"]
    dx = float(pose["dx"])
    dy = float(pose["dy"])
    tilt = float(pose["tilt"])
    flare = float(pose["quillFlare"])
    cx, cy = 130.0, 150.0

    sample_pts: List[Tuple[float, float]] = []

    def track_circle(x: float, y: float, r: float) -> None:
        for sx in (x - r, x + r):
            for sy in (y - r, y + r):
                sample_pts.append(_transform_point(sx, sy, cx, cy, dx, dy, tilt))

    def track_ellipse(x: float, y: float, rx: float, ry: float) -> None:
        for sx in (x - rx, x + rx):
            for sy in (y - ry, y + ry):
                sample_pts.append(_transform_point(sx, sy, cx, cy, dx, dy, tilt))

    def track_unrotated_circle(x: float, y: float, r: float) -> None:
        for sx in (x - r, x + r):
            for sy in (y - r, y + r):
                sample_pts.append((sx, sy))

    parts: List[str] = [
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {CANVAS_SIZE} {CANVAS_SIZE}" width="{CANVAS_SIZE}" height="{CANVAS_SIZE}">',
        "  <defs>",
        f'    <radialGradient id="halo_{state["key"]}" cx="50%" cy="55%" r="48%">',
        f'      <stop offset="0%" stop-color="{accent}" stop-opacity="0.28"/>',
        f'      <stop offset="100%" stop-color="{accent}" stop-opacity="0"/>',
        "    </radialGradient>",
        f'    <linearGradient id="quills_{state["key"]}" x1="0%" y1="0%" x2="0%" y2="100%">',
        f'      <stop offset="0%" stop-color="{PALETTE["quill_base"]}"/>',
        f'      <stop offset="100%" stop-color="{PALETTE["quill_deep"]}"/>',
        "    </linearGradient>",
        "  </defs>",
    ]

    # Ambient aura halo strictly inside 260x260 safe bounds
    parts.append(f'  <circle cx="{cx + dx:.1f}" cy="{cy + dy:.1f}" r="71.0" fill="url(#halo_{state["key"]})"/>')
    track_unrotated_circle(cx + dx, cy + dy, 71.0)

    # Subtle ground shadow anchored cleanly inside SAFE_MAX_Y
    parts.append(
        f'  <ellipse cx="{cx + dx * 0.4:.1f}" cy="218.0" rx="54.0" ry="8.0" fill="{PALETTE["ink"]}" fill-opacity="0.34"/>'
    )
    track_unrotated_circle(cx + dx * 0.4, 218.0, 8.0)

    # Rotated character root group
    parts.append(f'  <g transform="translate({dx:.1f} {dy:.1f}) rotate({tilt:.1f} {cx:.1f} {cy:.1f})">')

    spikes = [
        (_s(36.0) - flare, _s(54.0) - flare * 0.5),
        (_s(48.0) - flare * 0.4, _s(41.0) - flare * 0.8),
        (130.0, _s(36.0) - flare),
        (_s(80.0) + flare * 0.4, _s(41.0) - flare * 0.8),
        (_s(92.0) + flare, _s(54.0) - flare * 0.5),
    ]
    quill_path = (
        f"M 59,154 Q 55,120 {spikes[0][0]:.1f},{spikes[0][1]:.1f} "
        f"L 85,106 Q 89,89 {spikes[1][0]:.1f},{spikes[1][1]:.1f} "
        f"L 114,93 Q 122,77 {spikes[2][0]:.1f},{spikes[2][1]:.1f} "
        f"L 146,93 Q 171,89 {spikes[3][0]:.1f},{spikes[3][1]:.1f} "
        f"L 175,106 Q 205,120 {spikes[4][0]:.1f},{spikes[4][1]:.1f} "
        f"Q 205,160 191,185 Q 130,207 69,185 Q 55,173 59,154 Z"
    )
    for sx, sy in spikes:
        sample_pts.append(_transform_point(sx, sy, cx, cy, dx, dy, tilt))
    parts.append(
        f'    <path d="{quill_path}" fill="url(#quills_{state["key"]})" stroke="{PALETTE["ink"]}" stroke-width="6.5" stroke-linejoin="round"/>'
    )

    for idx, (sx, sy) in enumerate(spikes):
        parts.append(f'    <circle cx="{sx:.1f}" cy="{sy + 5.0:.1f}" r="6.9" fill="{accent}"/>')
        if idx in (1, 2, 3):
            parts.append(f'    <circle cx="{sx:.1f}" cy="{sy + 5.0:.1f}" r="2.8" fill="{PALETTE["eye_glint"]}" fill-opacity="0.72"/>')

    # Round woodland ears
    for ear_x in (83.0, 177.0):
        parts.append(f'    <circle cx="{ear_x:.1f}" cy="116.0" r="15.2" fill="{PALETTE["coat"]}" stroke="{PALETTE["ink"]}" stroke-width="5.6"/>')
        parts.append(f'    <circle cx="{ear_x:.1f}" cy="117.0" r="7.7" fill="{PALETTE["ear_inner"]}"/>')
        track_circle(ear_x, 116.0, 18.0)

    # Belly & cream face dome
    parts.append(f'    <ellipse cx="130.0" cy="160.0" rx="61.0" ry="48.8" fill="{PALETTE["coat"]}" stroke="{PALETTE["ink"]}" stroke-width="6.0"/>')
    parts.append(f'    <ellipse cx="130.0" cy="163.5" rx="45.7" ry="36.5" fill="{PALETTE["face_cream"]}"/>')
    track_ellipse(130.0, 160.0, 64.0, 51.8)

    # Blush
    parts.append(f'    <ellipse cx="95.5" cy="167.5" rx="8.5" ry="5.3" fill="{PALETTE["blush"]}" fill-opacity="0.72"/>')
    parts.append(f'    <ellipse cx="164.5" cy="167.5" rx="8.5" ry="5.3" fill="{PALETTE["blush"]}" fill-opacity="0.72"/>')

    # Eyes
    eye_style = pose["eyeStyle"]
    if eye_style == "closed":
        parts.append(f'    <path d="M 97.5,154.5 Q 107.6,162.5 117.8,154.5" fill="none" stroke="{PALETTE["ink"]}" stroke-width="5.6" stroke-linecap="round"/>')
        parts.append(f'    <path d="M 142.2,154.5 Q 152.3,162.5 162.5,154.5" fill="none" stroke="{PALETTE["ink"]}" stroke-width="5.6" stroke-linecap="round"/>')
    elif eye_style == "happy":
        parts.append(f'    <path d="M 97.5,156.5 Q 107.6,144.2 117.8,156.5" fill="none" stroke="{PALETTE["ink"]}" stroke-width="5.6" stroke-linecap="round"/>')
        parts.append(f'    <path d="M 142.2,156.5 Q 152.3,144.2 162.5,156.5" fill="none" stroke="{PALETTE["ink"]}" stroke-width="5.6" stroke-linecap="round"/>')
    elif eye_style == "xEyes":
        parts.append(f'    <path d="M 99.5,146.2 L 113.8,160.5" fill="none" stroke="{PALETTE["ink"]}" stroke-width="5.6" stroke-linecap="round"/>')
        parts.append(f'    <path d="M 113.8,146.2 L 99.5,160.5" fill="none" stroke="{PALETTE["ink"]}" stroke-width="5.6" stroke-linecap="round"/>')
        parts.append(f'    <path d="M 146.2,146.2 L 160.5,160.5" fill="none" stroke="{PALETTE["ink"]}" stroke-width="5.6" stroke-linecap="round"/>')
        parts.append(f'    <path d="M 160.5,146.2 L 146.2,160.5" fill="none" stroke="{PALETTE["ink"]}" stroke-width="5.6" stroke-linecap="round"/>')
    elif eye_style == "winkLeft":
        parts.append(f'    <path d="M 97.5,154.5 Q 107.6,144.2 117.8,154.5" fill="none" stroke="{PALETTE["ink"]}" stroke-width="5.6" stroke-linecap="round"/>')
        parts.append(f'    <circle cx="152.3" cy="152.3" r="8.1" fill="{PALETTE["ink"]}"/>')
        parts.append(f'    <circle cx="155.2" cy="149.5" r="2.8" fill="{PALETTE["eye_glint"]}"/>')
    elif eye_style == "winkRight":
        parts.append(f'    <circle cx="107.6" cy="152.3" r="8.1" fill="{PALETTE["ink"]}"/>')
        parts.append(f'    <circle cx="110.5" cy="149.5" r="2.8" fill="{PALETTE["eye_glint"]}"/>')
        parts.append(f'    <path d="M 142.2,154.5 Q 152.3,144.2 162.5,154.5" fill="none" stroke="{PALETTE["ink"]}" stroke-width="5.6" stroke-linecap="round"/>')
    else:
        r_eye = 8.9 if eye_style == "wide" else 7.7
        shift_y = -2.8 if eye_style == "lookUp" else 0.0
        parts.append(f'    <circle cx="107.6" cy="{152.3 + shift_y:.1f}" r="{r_eye:.1f}" fill="{PALETTE["ink"]}"/>')
        parts.append(f'    <circle cx="152.3" cy="{152.3 + shift_y:.1f}" r="{r_eye:.1f}" fill="{PALETTE["ink"]}"/>')
        parts.append(f'    <circle cx="110.3" cy="{149.3 + shift_y:.1f}" r="2.8" fill="{PALETTE["eye_glint"]}"/>')
        parts.append(f'    <circle cx="155.0" cy="{149.3 + shift_y:.1f}" r="2.8" fill="{PALETTE["eye_glint"]}"/>')
        if eye_style == "focused":
            parts.append(f'    <line x1="97.5" y1="140.2" x2="117.8" y2="144.2" stroke="{PALETTE["ink"]}" stroke-width="4.8" stroke-linecap="round"/>')
            parts.append(f'    <line x1="162.5" y1="140.2" x2="142.2" y2="144.2" stroke="{PALETTE["ink"]}" stroke-width="4.8" stroke-linecap="round"/>')

    # Nose & mouth
    parts.append(f'    <ellipse cx="130.0" cy="163.5" rx="6.9" ry="4.9" fill="{PALETTE["ink"]}"/>')
    mouth = pose["mouth"]
    if mouth in ("cheer", "laugh"):
        parts.append(f'    <path d="M 119.8,170.6 Q 130.0,182.8 140.2,170.6 Z" fill="{PALETTE["blush"]}" stroke="{PALETTE["ink"]}" stroke-width="4.0"/>')
    elif mouth == "wavy":
        parts.append(f'    <path d="M 117.8,174.7 Q 123.9,168.6 130.0,174.7 Q 136.1,180.8 142.2,174.7" fill="none" stroke="{PALETTE["ink"]}" stroke-width="4.5" stroke-linecap="round"/>')
    elif mouth in ("surprise", "sleepO"):
        parts.append(f'    <circle cx="130.0" cy="174.7" r="4.5" fill="{PALETTE["ink"]}"/>')
    elif mouth == "curious":
        parts.append(f'    <path d="M 121.9,172.7 Q 130.0,174.7 138.1,170.6" fill="none" stroke="{PALETTE["ink"]}" stroke-width="4.5" stroke-linecap="round"/>')
    else:
        parts.append(f'    <path d="M 119.8,170.6 Q 130.0,179.8 140.2,170.6" fill="none" stroke="{PALETTE["ink"]}" stroke-width="4.5" stroke-linecap="round"/>')

    # Paws + feet
    paw_mode = pose["pawMode"]
    if paw_mode == "waveRight":
        parts.append(f'    <ellipse cx="95.5" cy="195.0" rx="11.2" ry="9.1" fill="{PALETTE["coat"]}" stroke="{PALETTE["ink"]}" stroke-width="4.8"/>')
        parts.append(f'    <ellipse cx="193.0" cy="152.3" rx="11.2" ry="9.8" fill="{PALETTE["face_cream"]}" stroke="{PALETTE["ink"]}" stroke-width="4.8"/>')
        track_circle(193.0, 152.3, 14.0)
    elif paw_mode == "cheerBoth":
        parts.append(f'    <ellipse cx="69.1" cy="146.2" rx="10.6" ry="9.8" fill="{PALETTE["face_cream"]}" stroke="{PALETTE["ink"]}" stroke-width="4.8"/>')
        parts.append(f'    <ellipse cx="190.9" cy="146.2" rx="10.6" ry="9.8" fill="{PALETTE["face_cream"]}" stroke="{PALETTE["ink"]}" stroke-width="4.8"/>')
        track_circle(69.1, 146.2, 13.0)
        track_circle(190.9, 146.2, 13.0)
    elif paw_mode == "chin":
        parts.append(f'    <ellipse cx="111.7" cy="184.8" rx="10.2" ry="8.5" fill="{PALETTE["face_cream"]}" stroke="{PALETTE["ink"]}" stroke-width="4.8"/>')
        parts.append(f'    <ellipse cx="156.4" cy="201.1" rx="11.2" ry="8.5" fill="{PALETTE["coat"]}" stroke="{PALETTE["ink"]}" stroke-width="4.8"/>')
    else:
        parts.append(f'    <ellipse cx="99.5" cy="203.1" rx="12.2" ry="8.5" fill="{PALETTE["coat"]}" stroke="{PALETTE["ink"]}" stroke-width="5.0"/>')
        parts.append(f'    <ellipse cx="160.5" cy="203.1" rx="12.2" ry="8.5" fill="{PALETTE["coat"]}" stroke="{PALETTE["ink"]}" stroke-width="5.0"/>')
        track_ellipse(99.5, 203.1, 15.2, 11.2)
        track_ellipse(160.5, 203.1, 15.2, 11.2)

    # Props strictly inside safe bubble clearance
    prop = pose["prop"]
    if prop == "sprout":
        parts.append(f'    <path d="M 130.0,73.1 Q 130.0,63.0 142.2,60.9 Q 138.1,71.1 130.0,73.1 Z" fill="{accent}" stroke="{PALETTE["ink"]}" stroke-width="3.2"/>')
        sample_pts.append(_transform_point(142.2, 60.9, cx, cy, dx, dy, tilt))
    elif prop == "thoughtDots":
        for bx, by, br in ((178.8, 77.2, 4.9), (190.9, 69.1, 6.3), (203.1, 63.0, 7.3)):
            parts.append(f'    <circle cx="{bx:.1f}" cy="{by:.1f}" r="{br:.1f}" fill="{accent}" stroke="{PALETTE["ink"]}" stroke-width="3.0"/>')
            track_circle(bx, by, br + 2.0)
    elif prop == "sparkArc":
        parts.append(f'    <path d="M 54.8,128.0 L 67.0,115.8 L 63.0,132.0" fill="none" stroke="{accent}" stroke-width="5.3" stroke-linecap="round"/>')
        parts.append(f'    <path d="M 205.2,128.0 L 193.0,115.8 L 197.0,132.0" fill="none" stroke="{accent}" stroke-width="5.3" stroke-linecap="round"/>')
    elif prop == "lantern":
        parts.append(f'    <circle cx="195.0" cy="81.2" r="12.2" fill="{accent}" stroke="{PALETTE["ink"]}" stroke-width="4.0"/>')
        parts.append(f'    <circle cx="195.0" cy="81.2" r="4.5" fill="{PALETTE["eye_glint"]}"/>')
        track_circle(195.0, 81.2, 14.2)
    elif prop == "crownLeaf":
        parts.append(f'    <polygon points="130,59.9 135.7,71.1 147.3,71.1 138.1,78.8 141.2,88.4 130,82.3 118.8,88.4 121.9,78.8 112.7,71.1 124.3,71.1" fill="{accent}" stroke="{PALETTE["ink"]}" stroke-width="3.6" stroke-linejoin="round"/>')
        track_circle(130.0, 74.1, 14.2)
    elif prop == "thornBang":
        parts.append(f'    <rect x="188.9" y="67.0" width="10.2" height="22.3" rx="5.1" fill="{accent}" stroke="{PALETTE["ink"]}" stroke-width="3.2"/>')
        parts.append(f'    <circle cx="194.0" cy="98.5" r="5.3" fill="{accent}" stroke="{PALETTE["ink"]}" stroke-width="3.0"/>')
        track_circle(194.0, 83.3, 18.0)
    elif prop == "sleepZ":
        parts.append(f'    <path d="M 178.8,87.3 L 193.0,87.3 L 178.8,101.6 L 193.0,101.6" fill="none" stroke="{accent}" stroke-width="4.8" stroke-linecap="round" stroke-linejoin="round"/>')
        parts.append(f'    <path d="M 197.0,67.0 L 209.2,67.0 L 197.0,79.2 L 209.2,79.2" fill="none" stroke="{accent}" stroke-width="4.0" stroke-linecap="round" stroke-linejoin="round"/>')
        track_circle(199.1, 75.2, 12.2)
    elif prop == "sparkLeft":
        parts.append(f'    <path d="M 48.8,125.9 L 60.9,138.1" fill="none" stroke="{accent}" stroke-width="5.3" stroke-linecap="round"/>')
        parts.append(f'    <path d="M 48.8,138.1 L 60.9,125.9" fill="none" stroke="{accent}" stroke-width="5.3" stroke-linecap="round"/>')
        track_circle(54.8, 132.0, 9.1)
    elif prop == "sparkRight":
        parts.append(f'    <path d="M 199.1,125.9 L 211.2,138.1" fill="none" stroke="{accent}" stroke-width="5.3" stroke-linecap="round"/>')
        parts.append(f'    <path d="M 199.1,138.1 L 211.2,125.9" fill="none" stroke="{accent}" stroke-width="5.3" stroke-linecap="round"/>')
        track_circle(205.2, 132.0, 9.1)
    elif prop == "starNotes":
        parts.append(f'    <circle cx="56.9" cy="97.5" r="6.9" fill="{accent}" stroke="{PALETTE["ink"]}" stroke-width="3.0"/>')
        parts.append(f'    <circle cx="203.1" cy="97.5" r="6.9" fill="{accent}" stroke="{PALETTE["ink"]}" stroke-width="3.0"/>')
        track_circle(56.9, 97.5, 9.1)
        track_circle(203.1, 97.5, 9.1)

    parts.append("  </g>")
    parts.append("</svg>")

    min_x = round(min(p[0] for p in sample_pts), 2)
    max_x = round(max(p[0] for p in sample_pts), 2)
    min_y = round(min(p[1] for p in sample_pts), 2)
    max_y = round(max(p[1] for p in sample_pts), 2)

    bounds = {
        "minX": min_x,
        "maxX": max_x,
        "minY": min_y,
        "maxY": max_y,
        "effectiveMinYWithBob": round(min_y - state["motionCurve"]["bobAmplitudePx"], 2),
    }
    return "\n".join(parts) + "\n", bounds


def verify_pack(pack: Dict, out_dir: Path | None = None) -> List[str]:
    """Run clipping, contrast, speech-bubble clearance, viewBox="0 0 260 260", and schema checks."""
    errors: List[str] = []

    ink_vs_light = contrast_ratio(PALETTE["ink"], PALETTE["light_backdrop"])
    muzzle_vs_ink = contrast_ratio(PALETTE["face_cream"], PALETTE["ink"])
    bubble_text_vs_bg = contrast_ratio(PALETTE["bubble_text"], PALETTE["bubble_bg"])
    if ink_vs_light < 10.0:
        errors.append(f"Outline contrast vs light backdrop too low: {ink_vs_light}")
    if muzzle_vs_ink < 10.0:
        errors.append(f"Muzzle contrast vs eye/nose ink too low: {muzzle_vs_ink}")
    if bubble_text_vs_bg < 7.0:
        errors.append(f"Speech bubble text contrast too low: {bubble_text_vs_bg}")

    for st in pack["states"]:
        b = st["verification"]["bounds"]
        if b["minX"] < SAFE_MIN_X or b["maxX"] > SAFE_MAX_X:
            errors.append(f"{st['key']}: horizontal clipping ({b['minX']}..{b['maxX']})")
        if b["minY"] < SAFE_MIN_Y or b["maxY"] > SAFE_MAX_Y:
            errors.append(f"{st['key']}: vertical clipping ({b['minY']}..{b['maxY']})")
        if st["verification"]["bubbleClearanceWithBobPx"] < 28.0:
            errors.append(
                f"{st['key']}: speech-bubble clearance too tight ({st['verification']['bubbleClearanceWithBobPx']}px)"
            )
        if st["verification"]["accentVsDarkContrast"] < 4.5:
            errors.append(
                f"{st['key']}: accent contrast on dark backdrop < 4.5 ({st['verification']['accentVsDarkContrast']})"
            )
        grid = st["pixelGrid16x16"]
        if len(grid) != 16 or any(len(r) != 16 for r in grid):
            errors.append(f"{st['key']}: pixelGrid16x16 is not strictly 16x16")
        if grid[0] != "." * 16 or grid[-1] != "." * 16:
            errors.append(f"{st['key']}: pixelGrid16x16 missing top/bottom safe transparent border")

    if out_dir is not None:
        for req_json in ("manifest.json", "rig_spec.json", "lines.json", "pack.json"):
            if not (out_dir / req_json).is_file():
                errors.append(f"Missing required schema file: {req_json}")
        for st in pack["states"]:
            svg_path = out_dir / st["svgFile"]
            if not svg_path.is_file():
                errors.append(f"Missing SVG file: {st['svgFile']}")
            else:
                svg_txt = svg_path.read_text(encoding="utf-8")
                if 'viewBox="0 0 260 260"' not in svg_txt:
                    errors.append(f"{st['svgFile']} missing viewBox=\"0 0 260 260\"")

    return errors


def generate_pack(out_dir: Path, mirror_dir: Path | None = None) -> Dict:
    states_dir = out_dir / "states"
    states_dir.mkdir(parents=True, exist_ok=True)

    pack_states: List[Dict] = []
    rig_spec_states: List[Dict] = []
    lines_map: Dict[str, Dict] = {}
    paired_files: List[str] = ["rig_spec.json", "lines.json"]
    sha_hasher = hashlib.sha256()

    for st in STATES:
        svg_text, bounds = build_state_svg(st)
        svg_rel = f"states/{st['key']}.svg"
        (out_dir / svg_rel).write_text(svg_text, encoding="utf-8")
        paired_files.append(svg_rel)
        sha_hasher.update(svg_text.encode("utf-8"))

        grid = _normalize_grid(st["grid"])
        phase_hz = st["motionCurve"]["phaseHz"]
        accent_dark = contrast_ratio(st["accent"], PALETTE["dark_backdrop"])
        bubble_clearance = round(bounds["minY"] - BUBBLE_ANCHOR_Y, 2)
        bubble_clearance_bob = round(bounds["effectiveMinYWithBob"] - BUBBLE_ANCHOR_Y, 2)

        motion_full = dict(st["motionCurve"])
        motion_full["fps60"] = {
            "frameIntervalMs": 16.667,
            "phaseRadPerFrame": round((2.0 * math.pi * phase_hz) / 60.0, 4),
            "maxBobPxPerFrame": round((2.0 * math.pi * phase_hz * st["motionCurve"]["bobAmplitudePx"]) / 60.0, 3),
        }
        motion_full["fps120"] = {
            "frameIntervalMs": 8.333,
            "phaseRadPerFrame": round((2.0 * math.pi * phase_hz) / 120.0, 4),
            "maxBobPxPerFrame": round((2.0 * math.pi * phase_hz * st["motionCurve"]["bobAmplitudePx"]) / 120.0, 3),
        }

        pack_states.append(
            {
                "key": st["key"],
                "label": st["label"],
                "livingPetEmotion": st["livingPetEmotion"],
                "priority": st["priority"],
                "blendMs": st["blendMs"],
                "ttlMs": st["ttlMs"],
                "accentHex": st["accent"],
                "statusLine": st["statusLine"],
                "speechBubble": {
                    "anchorX": 130,
                    "anchorY": int(BUBBLE_ANCHOR_Y),
                    "bubbleOffsetDp": BUBBLE_OFFSET_DP,
                    "clearancePx": bubble_clearance,
                    "maxWidthPx": 224,
                    "placement": "top-center",
                },
                "motionCurve": motion_full,
                "svgFile": svg_rel,
                "pixelGrid16x16": grid,
                "verification": {
                    "bounds": bounds,
                    "bubbleClearancePx": bubble_clearance,
                    "bubbleClearanceWithBobPx": bubble_clearance_bob,
                    "clipped": (
                        bounds["minX"] < SAFE_MIN_X
                        or bounds["maxX"] > SAFE_MAX_X
                        or bounds["minY"] < SAFE_MIN_Y
                        or bounds["maxY"] > SAFE_MAX_Y
                    ),
                    "accentVsDarkContrast": accent_dark,
                },
            }
        )

        rig_spec_states.append(
            {
                "key": st["key"],
                "label": st["label"],
                "priority": st["priority"],
                "blendMs": st["blendMs"],
                "ttlMs": st["ttlMs"],
                "livingPetEmotion": st["livingPetEmotion"],
                "accentHex": st["accent"],
                "svgFile": svg_rel,
                "motionCurve": motion_full,
                "pixelGrid16x16": grid,
            }
        )

        lines_map[st["key"]] = {
            "primary": st["statusLine"],
            "alternates": st["altLines"],
            "accentHex": st["accent"],
        }

    # Add telemetry / event keys into lines.json cleanly
    lines_events = {
        "charging": lines_map["working"]["primary"],
        "lowBattery": lines_map["notification"]["primary"],
        "thermalAlert": lines_map["error"]["primary"],
        "paused": lines_map["sleeping"]["primary"],
        "patLeft": lines_map["tapLeft"]["primary"],
        "patRight": lines_map["tapRight"]["primary"],
        "tickle": lines_map["tickle"]["primary"],
    }

    rig_spec = {
        "schemaVersion": 1,
        "rigId": "bramble",
        "name": "Bramble (Moss Hedgehog)",
        "viewBox": f"0 0 {CANVAS_SIZE} {CANVAS_SIZE}",
        "defaultState": "idle",
        "pausedState": "sleeping",
        "bubbleOffsetDp": BUBBLE_OFFSET_DP,
        "fpsCap": 120,
        "palette": PALETTE,
        "states": rig_spec_states,
    }
    rig_spec_bytes = (json.dumps(rig_spec, indent=2) + "\n").encode("utf-8")
    sha_hasher.update(rig_spec_bytes)

    lines_doc = {
        "schemaVersion": 1,
        "rigId": "bramble",
        "bubbleOffsetDp": BUBBLE_OFFSET_DP,
        "states": lines_map,
        "events": lines_events,
    }
    lines_bytes = (json.dumps(lines_doc, indent=2) + "\n").encode("utf-8")
    sha_hasher.update(lines_bytes)

    manifest_doc = {
        "schemaVersion": 1,
        "rigId": "bramble",
        "name": "Bramble (Moss Hedgehog)",
        "species": "Woodland Moss-Quill Hedgehog",
        "author": "ALWAYS POSSIBLE",
        "version": "1.0.0",
        "format": "SVG_PACK",
        "entryFileName": "rig_spec.json",
        "linesFileName": "lines.json",
        "viewBox": f"0 0 {CANVAS_SIZE} {CANVAS_SIZE}",
        "fpsCap": 120,
        "bubbleOffsetDp": BUBBLE_OFFSET_DP,
        "supportedStates": [st["key"] for st in STATES],
        "pairedFiles": paired_files,
        "sha256": sha_hasher.hexdigest(),
    }

    pack = {
        "schemaVersion": 1,
        "id": "bramble",
        "name": "Bramble",
        "species": "Woodland Moss-Quill Hedgehog",
        "author": "ALWAYS POSSIBLE",
        "version": "1.0.0",
        "targetRuntime": "LivingPet Floated Mode",
        "format": "SVG + 16x16 Pixel Grid",
        "fpsCap": 120,
        "bubbleOffsetDp": BUBBLE_OFFSET_DP,
        "canvas": {
            "width": CANVAS_SIZE,
            "height": CANVAS_SIZE,
            "viewBox": f"0 0 {CANVAS_SIZE} {CANVAS_SIZE}",
            "safeBounds": {
                "minX": SAFE_MIN_X,
                "maxX": SAFE_MAX_X,
                "minY": SAFE_MIN_Y,
                "maxY": SAFE_MAX_Y,
            },
            "speechBubbleAnchorY": BUBBLE_ANCHOR_Y,
            "pixelGridSize": 16,
            "pixelGridLegend": {
                ".": "transparent",
                "o": PALETTE["ink"],
                "q": PALETTE["quill_base"],
                "m": PALETTE["quill_tip"],
                "b": PALETTE["coat"],
                "f": PALETTE["face_cream"],
                "c": PALETTE["blush"],
                "e": PALETTE["ink"],
                "w": PALETTE["eye_glint"],
                "a": "state.accentHex",
            },
        },
        "palette": PALETTE,
        "contrastAudit": {
            "inkVsLightWallpaper": contrast_ratio(PALETTE["ink"], PALETTE["light_backdrop"]),
            "muzzleVsInk": contrast_ratio(PALETTE["face_cream"], PALETTE["ink"]),
            "coatVsLightWallpaper": contrast_ratio(PALETTE["coat"], PALETTE["light_backdrop"]),
            "quillTipVsDarkBackdrop": contrast_ratio(PALETTE["quill_tip"], PALETTE["dark_backdrop"]),
            "bubbleTextVsGlassBg": contrast_ratio(PALETTE["bubble_text"], PALETTE["bubble_bg"]),
        },
        "pacingNotes": {
            "targetRefreshRatesHz": [120, 90, 60, 30],
            "smoothstepTransitionMs": 280,
            "thermalStepDownPolicy": "120Hz -> 60Hz at >=39.5C or low battery (<=25%) -> 30Hz at >=43.0C or Battery Saver -> 0Hz on screen-off / pause",
            "frameBudget60HzMs": 16.667,
            "frameBudget120HzMs": 8.333,
        },
        "states": pack_states,
    }

    (out_dir / "rig_spec.json").write_bytes(rig_spec_bytes)
    (out_dir / "lines.json").write_bytes(lines_bytes)
    (out_dir / "manifest.json").write_text(json.dumps(manifest_doc, indent=2) + "\n", encoding="utf-8")
    (out_dir / "pack.json").write_text(json.dumps(pack, indent=2) + "\n", encoding="utf-8")

    errors = verify_pack(pack, out_dir=out_dir)
    if errors:
        raise AssertionError("Bramble pack verification failed:\n - " + "\n - ".join(errors))

    report_lines = [
        "# Bramble Floating Pet Pack Verification",
        "",
        "- **Character**: Bramble (Woodland Moss-Quill Hedgehog)",
        "- **Schema**: `manifest.json` + `rig_spec.json` (priority + `blendMs`) + `lines.json` + `states/*.svg` (`viewBox=\"0 0 260 260\"`)",
        f"- **Bubble Clearance**: `bubbleOffsetDp = {BUBBLE_OFFSET_DP}dp` above safe canvas (`>= 28px` clearance at peak bob)",
        f"- **Contrast Ratios**: ink vs light `{pack['contrastAudit']['inkVsLightWallpaper']}:1`, cream muzzle vs ink `{pack['contrastAudit']['muzzleVsInk']}:1`, moss glow vs AMOLED `{pack['contrastAudit']['quillTipVsDarkBackdrop']}:1`, speech bubble text `{pack['contrastAudit']['bubbleTextVsGlassBg']}:1`",
        "- **Pacing**: Supports `120 Hz` (`8.33 ms`) and `60 Hz` (`16.67 ms`) with thermal/battery safety fallback (`120 -> 60 -> 30 -> 0 FPS`)",
        "",
        "| State | Priority | Blend (ms) | Status Line | Bounds (X / Y) | Bubble Clearance (with Bob) | Clipped? |",
        "|---|---:|---:|---|---|---:|:---:|",
    ]
    for st in pack_states:
        b = st["verification"]["bounds"]
        report_lines.append(
            f"| `{st['key']}` | {st['priority']} | {st['blendMs']} | {st['statusLine']} | X `{b['minX']}..{b['maxX']}`, Y `{b['minY']}..{b['maxY']}` | {st['verification']['bubbleClearancePx']}px ({st['verification']['bubbleClearanceWithBobPx']}px) | {'YES' if st['verification']['clipped'] else 'NO'} |"
        )
    (out_dir / "VERIFICATION.md").write_text("\n".join(report_lines) + "\n", encoding="utf-8")

    if mirror_dir is not None and mirror_dir.resolve() != out_dir.resolve():
        mirror_states = mirror_dir / "states"
        mirror_states.mkdir(parents=True, exist_ok=True)
        for name in ("manifest.json", "rig_spec.json", "lines.json", "pack.json"):
            shutil.copy2(out_dir / name, mirror_dir / name)
        for svg_path in sorted(states_dir.glob("*.svg")):
            shutil.copy2(svg_path, mirror_states / svg_path.name)

    return pack


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate & verify the Bramble floating pet pack.")
    parser.add_argument("--out", default="assets/floating_packs/bramble", help="Primary output pack directory")
    parser.add_argument(
        "--android-mirror",
        default="app/src/main/assets/floating_packs/bramble",
        help="Optional Android assets mirror directory",
    )
    parser.add_argument("--verify-only", action="store_true", help="Verify existing pack without overwriting")
    args = parser.parse_args()

    out_dir = Path(args.out)
    if args.verify_only:
        pack = json.loads((out_dir / "pack.json").read_text(encoding="utf-8"))
        errs = verify_pack(pack, out_dir=out_dir)
        if errs:
            print("FAILED:\n" + "\n".join(errs), file=sys.stderr)
            return 1
        print(f"OK: {len(pack['states'])} Bramble states (260x260 viewBox + manifest/rig_spec/lines) verified cleanly.")
        return 0

    mirror = Path(args.android_mirror) if args.android_mirror else None
    pack = generate_pack(out_dir, mirror_dir=mirror)
    print(f"Generated Bramble pack ({len(pack['states'])} states, 260x260 SVGs + manifest/rig_spec/lines) at {out_dir}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
