#!/usr/bin/env python3
"""Process generated sprites/backdrops and synthesize crisp 16-bit pixel-art fallback assets.

Produces:
- 6 atmospheric 16-bit portrait backdrops (576 x 1024 RGB PNG, 0.68x brightness + vignette)
- 20 crisp transparent RGBA sprites (48-96 px height)
- Dark checkerboard (#1C1412 / #2C201C) contact sheet in scratch/ for visual QA
"""

from __future__ import annotations

import glob
import math
import os
from collections import deque
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageEnhance

CONV_ID = "0951f555-3dff-4bfc-9314-b19f338d8e03"
ART_DIR = Path(f"/Users/guy/.gemini/antigravity-cli/brain/{CONV_ID}")
REPO_ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = REPO_ROOT / "app" / "src" / "main" / "assets" / "sprites"
CONTACT_PATH = ART_DIR / "scratch" / "sprite_contact_sheet.png"

BAYER4 = np.array(
    [
        [0, 8, 2, 10],
        [12, 4, 14, 6],
        [3, 11, 1, 9],
        [15, 7, 13, 5],
    ],
    dtype=np.float32,
) / 16.0 - 0.5


def find_latest(name: str) -> Path | None:
    matches = sorted(ART_DIR.glob(f"{name}_*.jpg"))
    return matches[-1] if matches else None


def is_magenta_bg(r: int, g: int, b: int, ref_r: float, ref_g: float, ref_b: float) -> bool:
    dist = math.sqrt((r - ref_r) ** 2 + (g - ref_g) ** 2 + (b - ref_b) ** 2)
    if dist <= 78.0:
        return True
    return r > 150 and b > 150 and g < min(r, b) * 0.65 and abs(r - b) < 90


def alpha_cut_magenta(path: Path, target_h: int) -> Image.Image:
    arr = np.array(Image.open(path).convert("RGBA"), dtype=np.uint8)
    h, w, _ = arr.shape
    corners = [arr[2, 2, :3], arr[2, w - 3, :3], arr[h - 3, 2, :3], arr[h - 3, w - 3, :3]]
    ref_r, ref_g, ref_b = [float(np.median([c[i] for c in corners])) for i in range(3)]
    bg_mask = np.zeros((h, w), dtype=bool)
    visited = np.zeros((h, w), dtype=bool)
    q: deque[tuple[int, int]] = deque()
    for x in range(w):
        for y in (0, h - 1):
            r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
            if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                visited[y, x] = True
                q.append((y, x))
    for y in range(h):
        for x in (0, w - 1):
            if not visited[y, x]:
                r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                    visited[y, x] = True
                    q.append((y, x))
    while q:
        cy, cx = q.popleft()
        bg_mask[cy, cx] = True
        for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            ny, nx = cy + dy, cx + dx
            if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx]:
                visited[ny, nx] = True
                r, g, b = int(arr[ny, nx, 0]), int(arr[ny, nx, 1]), int(arr[ny, nx, 2])
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                    q.append((ny, nx))
    r_ch, g_ch, b_ch = arr[:, :, 0].astype(np.int16), arr[:, :, 1].astype(np.int16), arr[:, :, 2].astype(np.int16)
    min_rb = np.minimum(r_ch, b_ch)
    bg_mask |= (r_ch > 180) & (b_ch > 180) & (g_ch < min_rb * 0.55) & (np.abs(r_ch - b_ch) < 85)
    nbr_bg = np.roll(bg_mask, -1, 0) | np.roll(bg_mask, 1, 0) | np.roll(bg_mask, -1, 1) | np.roll(bg_mask, 1, 1)
    bg_mask |= nbr_bg & (r_ch > 165) & (b_ch > 165) & (g_ch < min_rb * 0.68) & (np.abs(r_ch - b_ch) < 95)
    arr[bg_mask, 3] = 0
    dilated = bg_mask.copy()
    for _ in range(2):
        dilated = dilated | np.roll(dilated, -1, 0) | np.roll(dilated, 1, 0) | np.roll(dilated, -1, 1) | np.roll(dilated, 1, 1)
    ys, xs = np.where(dilated & (~bg_mask))
    for y, x in zip(ys, xs):
        r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
        if r > g + 28 and b > g + 28:
            lum = int(0.3 * r + 0.59 * g + 0.11 * b)
            arr[y, x, 0] = min(r, max(g, lum))
            arr[y, x, 2] = min(b, max(g, lum))
            if g < min(r, b) * 0.78 and (r + b) > 260:
                arr[y, x, 3] = 64
    out = Image.fromarray(arr, mode="RGBA")
    bbox = out.getbbox()
    if bbox:
        out = out.crop((max(0, bbox[0] - 2), max(0, bbox[1] - 2), min(w, bbox[2] + 2), min(h, bbox[3] + 2)))
    if out.height > 0:
        nw = max(1, int(round(out.width * (target_h / float(out.height)))))
        out = out.resize((nw, target_h), Image.Resampling.LANCZOS)
    return out


def apply_vignette_and_brightness(img: Image.Image, brightness: float = 0.68) -> Image.Image:
    img = img.convert("RGB").resize((576, 1024), Image.Resampling.LANCZOS)
    img = ImageEnhance.Brightness(img).enhance(brightness)
    arr = np.array(img, dtype=np.float32)
    h, w, _ = arr.shape
    yy, xx = np.mgrid[0:h, 0:w]
    nx = (xx / w - 0.5) * 2.0
    ny = (yy / h - 0.5) * 2.0
    vig = np.clip(1.0 - 0.34 * (nx * nx * 0.55 + ny * ny * 0.45), 0.50, 1.0)[..., None]
    return Image.fromarray(np.clip(arr * vig, 0, 255).astype(np.uint8), mode="RGB")


def dither_16bit(rgb: np.ndarray, levels: int = 8) -> np.ndarray:
    h, w, _ = rgb.shape
    tile = np.tile(BAYER4, (h // 4 + 1, w // 4 + 1))[:h, :w, None]
    step = 255.0 / (levels - 1)
    q = np.clip(np.round((rgb + tile * step * 0.85) / step) * step, 0, 255)
    return q.astype(np.uint8)


def synth_backdrop(name: str) -> Image.Image:
    # Render at 144x256 true 16-bit pixel grid then upscale cleanly 4x -> 576x1024
    w, h = 144, 256
    yy, xx = np.mgrid[0:h, 0:w]
    t = yy / float(h)
    palettes = {
        "bg_courtyard": ((34, 62, 118), (18, 32, 68), (10, 16, 34), (96, 165, 250)),
        "bg_canyon": ((30, 52, 108), (16, 26, 58), (9, 14, 30), (56, 189, 248)),
        "bg_frostfang": ((20, 68, 92), (14, 34, 64), (8, 16, 32), (52, 211, 153)),
        "bg_skyforge": ((104, 62, 28), (46, 30, 38), (14, 16, 32), (251, 191, 36)),
        "bg_mire": ((16, 66, 68), (12, 34, 46), (7, 16, 28), (45, 212, 191)),
        "bg_citadel": ((42, 24, 86), (20, 16, 52), (8, 10, 26), (34, 211, 238)),
    }
    top_c, mid_c, bot_c, acc_c = palettes[name]
    canvas = np.zeros((h, w, 3), dtype=np.float32)
    for c in range(3):
        upper = top_c[c] * (1.0 - np.clip(t * 2.2, 0, 1)) + mid_c[c] * np.clip(t * 2.2, 0, 1)
        lower = mid_c[c] * (1.0 - np.clip((t - 0.45) * 1.8, 0, 1)) + bot_c[c] * np.clip((t - 0.45) * 1.8, 0, 1)
        canvas[:, :, c] = np.where(t < 0.45, upper, lower)

    img = Image.fromarray(dither_16bit(canvas, levels=10), mode="RGB")
    draw = ImageDraw.Draw(img)
    rng = np.random.default_rng(abs(hash(name)) % 100000)

    # Stars / particles in upper sky
    for _ in range(42):
        sx = int(rng.integers(2, w - 2))
        sy = int(rng.integers(2, 95))
        bright = int(rng.integers(140, 240))
        draw.point((sx, sy), fill=(bright, bright, min(255, bright + 15)))

    if name == "bg_courtyard":
        # Distant sunlit cloud bands + aqueduct arches in top horizon
        for cx, cy, rw, rh in ((28, 36, 22, 7), (96, 28, 26, 8), (64, 48, 20, 6)):
            draw.ellipse([cx - rw, cy - rh, cx + rw, cy + rh], fill=(135, 175, 220))
        draw.rectangle([0, 62, w, 92], fill=(28, 42, 78))
        for ax in range(6, w, 22):
            draw.pieslice([ax, 70, ax + 14, 98], 180, 360, fill=(14, 24, 50))
        draw.rectangle([0, 60, w, 63], fill=(70, 108, 168))
    elif name == "bg_frostfang":
        # Aurora ribbons + glacier spires
        for x in range(w):
            ay = int(32 + 8 * math.sin(x * 0.08) + 4 * math.cos(x * 0.17))
            draw.line([(x, ay), (x, ay + 14)], fill=acc_c)
        peaks = [(0, 96), (18, 52), (38, 88), (58, 42), (82, 86), (108, 46), (130, 82), (144, 62), (144, 110), (0, 110)]
        draw.polygon(peaks, fill=(22, 54, 82))
        draw.line(peaks[:9], fill=(165, 243, 252), width=1)
    elif name == "bg_skyforge":
        # Cloud sea + brass towers
        for bx, bw, bh in ((14, 16, 52), (48, 12, 38), (112, 18, 58)):
            draw.rectangle([bx, 98 - bh, bx + bw, 98], fill=(64, 42, 32), outline=(180, 126, 48))
            draw.polygon([(bx - 2, 98 - bh), (bx + bw // 2, 98 - bh - 12), (bx + bw + 2, 98 - bh)], fill=acc_c)
        for cx in range(-10, w + 10, 20):
            draw.ellipse([cx, 84, cx + 28, 106], fill=(92, 62, 44))
    elif name == "bg_mire":
        # Cavern stalactites + glowing mineral veins
        for sx in range(4, w, 14):
            sh = int(rng.integers(14, 42))
            draw.polygon([(sx, 0), (sx + 10, 0), (sx + 5, sh)], fill=(10, 26, 36))
        for vx, vy in ((16, 34), (42, 22), (88, 30), (122, 40)):
            draw.line([(vx, vy), (vx + 8, vy + 14), (vx + 4, vy + 28)], fill=acc_c, width=2)
    elif name == "bg_citadel":
        # Monolith silhouettes + astral beams
        for mx, mw, mh in ((10, 14, 62), (34, 10, 44), (66, 16, 70), (104, 12, 50), (126, 14, 64)):
            draw.rectangle([mx, 96 - mh, mx + mw, 96], fill=(18, 16, 46), outline=(76, 29, 149))
            draw.line([(mx + mw // 2, 0), (mx + mw // 2, 96 - mh)], fill=(34, 211, 238))

    # Crisp 4x pixel upscale then vignette
    up = img.resize((576, 1024), Image.Resampling.NEAREST)
    return apply_vignette_and_brightness(up, brightness=0.72)


def add_pixel_outline(rgba: np.ndarray, outline_rgb=(10, 14, 28, 255)) -> np.ndarray:
    h, w, _ = rgba.shape
    solid = rgba[:, :, 3] > 128
    nbr = np.zeros_like(solid)
    for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        shifted = np.roll(np.roll(solid, dy, axis=0), dx, axis=1)
        nbr |= shifted
    outline_mask = nbr & (~solid)
    out = rgba.copy()
    out[outline_mask] = outline_rgb
    return out


def synth_sphere(base_c, mid_c, hi_c, stripe_c, target_h: int) -> Image.Image:
    sz = 32
    arr = np.zeros((sz, sz, 4), dtype=np.uint8)
    cx = cy = 15.5
    r = 12.2
    for y in range(sz):
        for x in range(sz):
            dx = (x - cx) / r
            dy = (y - cy) / r
            d2 = dx * dx + dy * dy
            if d2 <= 1.0:
                nz = math.sqrt(max(0.0, 1.0 - d2))
                # Light from top-left (-0.55, -0.60, 0.58)
                ndotl = max(0.0, -0.55 * dx - 0.60 * dy + 0.58 * nz)
                bayer = BAYER4[y % 4, x % 4] * 0.14
                val = ndotl + bayer
                if abs(dx * 0.7 - dy * 0.7) < 0.14 and d2 < 0.85:
                    c = stripe_c
                elif val > 0.78:
                    c = hi_c
                elif val > 0.42:
                    c = mid_c
                else:
                    c = base_c
                arr[y, x] = (c[0], c[1], c[2], 255)
    # Specular glint
    for gx, gy in ((10, 10), (11, 10), (10, 11)):
        arr[gy, gx] = (248, 252, 255, 255)
    arr = add_pixel_outline(arr)
    return Image.fromarray(arr, mode="RGBA").resize((target_h, target_h), Image.Resampling.NEAREST)


def synth_sprite(name: str, target_h: int) -> Image.Image:
    if name == "sphere_cobalt":
        return synth_sphere((20, 62, 148), (37, 132, 232), (103, 232, 249), (34, 211, 238), target_h)
    if name == "sphere_quartz":
        return synth_sphere((64, 148, 186), (125, 218, 248), (224, 248, 255), (248, 250, 252), target_h)
    if name == "sphere_magnetite":
        return synth_sphere((36, 42, 58), (74, 85, 108), (148, 163, 184), (245, 158, 11), target_h)
    if name == "sphere_aero":
        return synth_sphere((128, 82, 16), (217, 152, 34), (253, 230, 138), (52, 211, 153), target_h)

    sz = 32
    img = Image.new("RGBA", (sz, sz), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    if name == "enemy_steel_ram":
        # Spiked metallic steel sphere with crimson eyes
        for ang in range(0, 360, 45):
            rad = math.radians(ang)
            sx = int(16 + 13 * math.cos(rad))
            sy = int(16 + 13 * math.sin(rad))
            d.polygon([(sx, sy), (int(16 + 7 * math.cos(rad + 0.3)), int(16 + 7 * math.sin(rad + 0.3))), (int(16 + 7 * math.cos(rad - 0.3)), int(16 + 7 * math.sin(rad - 0.3)))], fill=(203, 213, 225, 255))
        d.ellipse([6, 6, 25, 25], fill=(100, 116, 139, 255))
        d.ellipse([8, 8, 21, 21], fill=(148, 163, 184, 255))
        d.rectangle([10, 13, 14, 16], fill=(239, 68, 68, 255))
        d.rectangle([17, 13, 21, 16], fill=(239, 68, 68, 255))
    elif name == "enemy_slime_a":
        d.ellipse([6, 9, 25, 26], fill=(16, 185, 129, 255))
        d.ellipse([8, 10, 21, 20], fill=(74, 222, 128, 255))
        d.ellipse([11, 12, 15, 15], fill=(217, 249, 157, 255))
        d.rectangle([11, 17, 13, 19], fill=(10, 24, 18, 255))
        d.rectangle([18, 17, 20, 19], fill=(10, 24, 18, 255))
    elif name == "enemy_slime_b":
        d.ellipse([4, 13, 27, 27], fill=(16, 185, 129, 255))
        d.ellipse([6, 14, 23, 22], fill=(132, 204, 22, 255))
        d.ellipse([10, 15, 14, 18], fill=(236, 252, 203, 255))
        d.rectangle([10, 19, 13, 21], fill=(10, 24, 18, 255))
        d.rectangle([19, 19, 22, 21], fill=(10, 24, 18, 255))
    elif name == "enemy_chaser":
        d.ellipse([5, 5, 26, 26], fill=(30, 34, 48, 255))
        d.ellipse([7, 7, 22, 22], fill=(55, 62, 84, 255))
        d.polygon([(3, 16), (8, 12), (8, 20)], fill=(148, 163, 184, 255))
        d.polygon([(28, 16), (23, 12), (23, 20)], fill=(148, 163, 184, 255))
        d.rectangle([10, 14, 21, 17], fill=(245, 158, 11, 255))
        d.rectangle([13, 15, 18, 16], fill=(254, 243, 199, 255))
    elif name == "prop_gust_fan":
        d.rectangle([5, 6, 26, 25], fill=(71, 85, 105, 255))
        d.ellipse([8, 8, 23, 23], fill=(15, 23, 42, 255))
        d.line([(16, 9), (16, 22)], fill=(56, 189, 248, 255), width=2)
        d.line([(9, 16), (22, 16)], fill=(56, 189, 248, 255), width=2)
        d.ellipse([14, 14, 18, 18], fill=(245, 158, 11, 255))
    elif name == "prop_chrono_shard":
        d.polygon([(16, 3), (25, 15), (16, 28), (7, 15)], fill=(245, 158, 11, 255))
        d.polygon([(16, 3), (21, 15), (16, 28), (11, 15)], fill=(253, 224, 71, 255))
        d.polygon([(16, 9), (19, 15), (16, 21), (13, 15)], fill=(103, 232, 249, 255))
    elif name == "prop_shield_prism":
        d.polygon([(16, 4), (25, 10), (25, 21), (16, 27), (7, 21), (7, 10)], fill=(14, 165, 233, 255))
        d.polygon([(16, 6), (22, 11), (22, 20), (16, 25), (10, 20), (10, 11)], fill=(52, 211, 153, 255))
        d.polygon([(16, 8), (20, 12), (16, 17), (12, 12)], fill=(224, 248, 255, 255))
    elif name == "prop_overdrive_ring":
        d.ellipse([4, 7, 27, 24], outline=(34, 211, 238, 255), width=4)
        d.ellipse([7, 9, 24, 22], outline=(250, 204, 21, 255), width=2)
    elif name == "prop_goal_beacon":
        d.polygon([(16, 2), (24, 12), (16, 22), (8, 12)], fill=(52, 211, 153, 255))
        d.polygon([(16, 5), (21, 12), (16, 19), (11, 12)], fill=(167, 243, 208, 255))
        d.rectangle([10, 22, 22, 28], fill=(245, 158, 11, 255))
    elif name == "prop_catapult_plate":
        d.polygon([(16, 9), (28, 16), (16, 23), (4, 16)], fill=(245, 158, 11, 255))
        d.polygon([(16, 11), (24, 16), (16, 21), (8, 16)], fill=(254, 240, 138, 255))
        d.polygon([(16, 13), (20, 16), (16, 18), (12, 16)], fill=(34, 211, 238, 255))
    elif name == "prop_flag_checkpoint":
        d.rectangle([10, 5, 12, 28], fill=(226, 232, 240, 255))
        d.polygon([(12, 5), (26, 10), (12, 16)], fill=(34, 211, 238, 255))
        d.polygon([(12, 7), (21, 10), (12, 13)], fill=(165, 243, 252, 255))
        d.ellipse([8, 26, 14, 29], fill=(100, 116, 139, 255))
    elif name == "fx_shard_burst":
        for p in (((16, 3), (18, 12), (14, 12)), ((28, 16), (19, 18), (19, 14)), ((16, 28), (14, 19), (18, 19)), ((3, 16), (12, 14), (12, 18))):
            d.polygon(p, fill=(103, 232, 249, 255))
        d.ellipse([12, 12, 20, 20], fill=(248, 250, 252, 255))
    elif name == "fx_splash_slime":
        for cx, cy, r in ((16, 16, 6), (8, 12, 3), (24, 11, 3), (10, 23, 3), (23, 22, 3)):
            d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(52, 211, 153, 255))
        d.ellipse([13, 13, 18, 18], fill=(190, 242, 100, 255))
    elif name == "emblem_title_sphere":
        # Rich 48x48 prism pedestal + cobalt sphere emblem
        sz2 = 48
        em = Image.new("RGBA", (sz2, sz2), (0, 0, 0, 0))
        ed = ImageDraw.Draw(em)
        ed.polygon([(24, 22), (41, 30), (24, 38), (7, 30)], fill=(56, 189, 248, 255))
        ed.polygon([(7, 30), (24, 38), (24, 45), (7, 37)], fill=(30, 58, 138, 255))
        ed.polygon([(24, 38), (41, 30), (41, 37), (24, 45)], fill=(15, 35, 82, 255))
        sph = synth_sphere((20, 62, 148), (37, 132, 232), (103, 232, 249), (34, 211, 238), 26)
        em.alpha_composite(sph, (11, 4))
        arr2 = add_pixel_outline(np.array(em, dtype=np.uint8))
        return Image.fromarray(arr2, mode="RGBA").resize((target_h, target_h), Image.Resampling.NEAREST)
    elif name == "icon_trophy_gauntlet":
        d.polygon([(8, 6), (24, 6), (21, 17), (11, 17)], fill=(245, 158, 11, 255))
        d.polygon([(10, 8), (18, 8), (17, 15), (12, 15)], fill=(253, 224, 71, 255))
        d.rectangle([14, 17, 18, 22], fill=(217, 119, 6, 255))
        d.rectangle([10, 22, 22, 26], fill=(180, 83, 9, 255))
    elif name == "icon_stopwatch_trial":
        d.rectangle([14, 4, 18, 7], fill=(148, 163, 184, 255))
        d.ellipse([6, 7, 26, 27], fill=(34, 211, 238, 255))
        d.ellipse([9, 10, 23, 24], fill=(15, 23, 42, 255))
        d.line([(16, 17), (16, 11)], fill=(248, 250, 252, 255), width=2)
        d.line([(16, 17), (21, 17)], fill=(245, 158, 11, 255), width=2)

    arr = add_pixel_outline(np.array(img, dtype=np.uint8))
    return Image.fromarray(arr, mode="RGBA").resize((target_h, target_h), Image.Resampling.NEAREST)


BACKDROPS = [
    "bg_courtyard",
    "bg_canyon",
    "bg_frostfang",
    "bg_skyforge",
    "bg_mire",
    "bg_citadel",
]

SPRITES = {
    "sphere_cobalt": 48,
    "sphere_quartz": 48,
    "sphere_magnetite": 48,
    "sphere_aero": 48,
    "enemy_steel_ram": 48,
    "enemy_slime_a": 48,
    "enemy_slime_b": 48,
    "enemy_chaser": 48,
    "prop_gust_fan": 48,
    "prop_chrono_shard": 40,
    "prop_shield_prism": 40,
    "prop_overdrive_ring": 44,
    "prop_goal_beacon": 48,
    "prop_catapult_plate": 44,
    "prop_flag_checkpoint": 48,
    "fx_shard_burst": 48,
    "fx_splash_slime": 48,
    "emblem_title_sphere": 96,
    "icon_trophy_gauntlet": 48,
    "icon_stopwatch_trial": 48,
}


def build_contact_sheet(bd_imgs: dict[str, Image.Image], sp_imgs: dict[str, Image.Image]) -> None:
    cols = 5
    cell_w, cell_h = 160, 140
    sp_rows = math.ceil(len(sp_imgs) / cols)
    bd_rows = 2
    sheet_w = cols * cell_w
    sheet_h = sp_rows * cell_h + bd_rows * 180
    sheet = Image.new("RGBA", (sheet_w, sheet_h), (20, 16, 14, 255))
    draw = ImageDraw.Draw(sheet)

    # Dark checkerboard behind sprites
    for idx, (name, sp) in enumerate(sp_imgs.items()):
        c = idx % cols
        r = idx // cols
        ox, oy = c * cell_w, r * cell_h
        for y in range(oy, oy + cell_h - 24, 12):
            for x in range(ox, ox + cell_w, 12):
                col = (28, 20, 18, 255) if ((x // 12 + y // 12) % 2 == 0) else (44, 32, 28, 255)
                draw.rectangle([x, y, min(ox + cell_w, x + 12), min(oy + cell_h - 24, y + 12)], fill=col)
        sx = ox + (cell_w - sp.width) // 2
        sy = oy + ((cell_h - 24) - sp.height) // 2
        sheet.alpha_composite(sp, (sx, sy))
        draw.text((ox + 6, oy + cell_h - 20), name, fill=(240, 244, 248, 255))

    y_off = sp_rows * cell_h + 8
    for idx, (name, bd) in enumerate(bd_imgs.items()):
        c = idx % 3
        r = idx // 3
        ox = c * 260 + 10
        oy = y_off + r * 170
        thumb = bd.resize((90, 150), Image.Resampling.LANCZOS).convert("RGBA")
        sheet.alpha_composite(thumb, (ox, oy))
        draw.text((ox + 98, oy + 60), name, fill=(240, 244, 248, 255))

    CONTACT_PATH.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(CONTACT_PATH)


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    bd_imgs: dict[str, Image.Image] = {}
    for name in BACKDROPS:
        src = find_latest(name)
        if src is not None:
            out = apply_vignette_and_brightness(Image.open(src), brightness=0.68)
        else:
            out = synth_backdrop(name)
        out.save(OUT_DIR / f"{name}.png", optimize=True)
        bd_imgs[name] = out

    sp_imgs: dict[str, Image.Image] = {}
    for name, th in SPRITES.items():
        src = find_latest(name)
        if src is not None:
            out = alpha_cut_magenta(src, th)
        else:
            out = synth_sprite(name, th)
        out.save(OUT_DIR / f"{name}.png", optimize=True)
        sp_imgs[name] = out

    build_contact_sheet(bd_imgs, sp_imgs)
    print(f"Processed {len(bd_imgs)} backdrops + {len(sp_imgs)} sprites; contact sheet at {CONTACT_PATH}")


if __name__ == "__main__":
    main()
