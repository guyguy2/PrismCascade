#!/usr/bin/env python3
"""Synthesize original 16-bit FM/arcade music tracks, loops, and Foley SFX for Prism Cascade."""

from __future__ import annotations

import math
import os
import random
import struct
import wave
from pathlib import Path
import numpy as np

SAMPLE_RATE = 22050
REPO_ROOT = Path(__file__).resolve().parent.parent
MUSIC_DIR = REPO_ROOT / "app" / "src" / "main" / "assets" / "music"
SFX_DIR = REPO_ROOT / "app" / "src" / "main" / "assets" / "sfx"


def write_wav(path: Path, samples: np.ndarray, target_db: float) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    peak = float(np.max(np.abs(samples)))
    if peak > 1e-9:
        target_amp = 10.0 ** (target_db / 20.0)
        samples = samples * (target_amp / peak)
    pcm = np.clip(samples * 32767.0, -32768, 32767).astype(np.int16)
    with wave.open(str(path), "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SAMPLE_RATE)
        wf.writeframes(pcm.tobytes())


def midi_to_hz(note: float) -> float:
    return 440.0 * (2.0 ** ((note - 69.0) / 12.0))


def fm_note(dur: float, freq: float, mod_ratio: float = 2.0, mod_index: float = 1.8, decay: float = 5.0) -> np.ndarray:
    t = np.arange(int(dur * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    env = np.exp(-decay * t) * np.minimum(1.0, t / 0.008)
    mod = mod_index * np.exp(-decay * 1.3 * t) * np.sin(2.0 * np.pi * freq * mod_ratio * t)
    return env * np.sin(2.0 * np.pi * freq * t + mod)


def noise_burst(dur: float, seed: int = 1) -> np.ndarray:
    rng = np.random.default_rng(seed)
    return rng.uniform(-1.0, 1.0, int(dur * SAMPLE_RATE)).astype(np.float32)


def lowpass(arr: np.ndarray, alpha: float) -> np.ndarray:
    out = np.empty_like(arr)
    acc = 0.0
    for i in range(len(arr)):
        acc += alpha * (arr[i] - acc)
        out[i] = acc
    return out


def drum_kick(dur: float = 0.14) -> np.ndarray:
    t = np.arange(int(dur * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    freq = 145.0 * np.exp(-24.0 * t) + 46.0
    phase = 2.0 * np.pi * np.cumsum(freq) / SAMPLE_RATE
    return np.sin(phase) * np.exp(-16.0 * t)


def drum_snare(dur: float = 0.12, seed: int = 7) -> np.ndarray:
    t = np.arange(int(dur * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    n = noise_burst(dur, seed)
    tone = np.sin(2.0 * np.pi * 185.0 * t) * np.exp(-26.0 * t)
    return n * np.exp(-22.0 * t) * 0.75 + tone * 0.45


def drum_hat(dur: float = 0.045, seed: int = 11) -> np.ndarray:
    t = np.arange(int(dur * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    n = noise_burst(dur, seed)
    # simple highpass via diff
    hp = np.diff(n, prepend=0.0)
    return hp * np.exp(-70.0 * t) * 0.4


def render_track(bpm: float, bars: int, bass_notes: list[int], lead_notes: list[int], arp_chords: list[list[int]]) -> np.ndarray:
    step_dur = 60.0 / bpm / 4.0  # 16th note
    total_steps = bars * 16
    total_samples = int(total_steps * step_dur * SAMPLE_RATE)
    buf = np.zeros(total_samples, dtype=np.float32)

    for step in range(total_steps):
        start = int(step * step_dur * SAMPLE_RATE)
        # Kick / snare / hat
        if step % 4 == 0:
            k = drum_kick()
            end = min(total_samples, start + len(k))
            buf[start:end] += k[: end - start] * 0.85
        if step % 8 == 4:
            s = drum_snare(seed=100 + step)
            end = min(total_samples, start + len(s))
            buf[start:end] += s[: end - start] * 0.65
        if step % 2 == 1:
            h = drum_hat(seed=200 + step)
            end = min(total_samples, start + len(h))
            buf[start:end] += h[: end - start] * 0.35

        # FM Bass on 8ths
        if step % 2 == 0:
            bn = bass_notes[(step // 2) % len(bass_notes)]
            if bn > 0:
                b = fm_note(step_dur * 1.8, midi_to_hz(bn), mod_ratio=1.0, mod_index=2.2, decay=6.5)
                end = min(total_samples, start + len(b))
                buf[start:end] += b[: end - start] * 0.55

        # Arpeggio every 16th
        chord = arp_chords[(step // 16) % len(arp_chords)]
        an = chord[step % len(chord)]
        a = fm_note(step_dur * 0.9, midi_to_hz(an), mod_ratio=2.0, mod_index=1.1, decay=11.0)
        end = min(total_samples, start + len(a))
        buf[start:end] += a[: end - start] * 0.28

        # Lead melody
        ln = lead_notes[step % len(lead_notes)]
        if ln > 0:
            l = fm_note(step_dur * 1.9, midi_to_hz(ln), mod_ratio=3.0, mod_index=1.6, decay=5.5)
            end = min(total_samples, start + len(l))
            buf[start:end] += l[: end - start] * 0.42

    # Subtle fade at very ends for seamless loop click prevention
    fade = min(128, len(buf) // 16)
    buf[:fade] *= np.linspace(0.0, 1.0, fade, dtype=np.float32)
    buf[-fade:] *= np.linspace(1.0, 0.0, fade, dtype=np.float32)
    return buf


def generate_music() -> None:
    # 1. title_cascade.wav (130 BPM, 8 bars, bright mixolydian synth-arcade)
    title_bass = [48, 48, 55, 48, 46, 46, 53, 46, 43, 43, 50, 43, 46, 48, 50, 55]
    title_lead = [72, 0, 76, 0, 79, 0, 77, 76, 74, 0, 72, 0, 70, 0, 72, 74] * 2
    title_chords = [[60, 64, 67, 72], [58, 62, 65, 70], [55, 59, 62, 67], [58, 62, 65, 70]]
    write_wav(MUSIC_DIR / "title_cascade.wav", render_track(130, 8, title_bass, title_lead, title_chords), -6.0)

    # 2. course_velocity.wav (138 BPM, 8 bars, upbeat melodic groove)
    vel_bass = [45, 57, 45, 57, 48, 60, 48, 60, 50, 62, 50, 62, 43, 55, 47, 55]
    vel_lead = [69, 0, 72, 76, 0, 74, 72, 0, 76, 0, 79, 76, 74, 72, 69, 0]
    vel_chords = [[57, 60, 64, 69], [60, 64, 67, 72], [62, 65, 69, 74], [55, 59, 62, 67]]
    write_wav(MUSIC_DIR / "course_velocity.wav", render_track(138, 8, vel_bass, vel_lead, vel_chords), -6.0)

    # 3. course_citadel.wav (146 BPM, 8 bars, high-energy minor climax)
    cit_bass = [40, 40, 52, 40, 43, 43, 55, 43, 45, 45, 57, 45, 47, 47, 59, 47]
    cit_lead = [76, 79, 83, 0, 81, 79, 76, 0, 74, 76, 79, 0, 83, 81, 79, 76]
    cit_chords = [[64, 67, 71, 76], [67, 71, 74, 79], [69, 72, 76, 81], [71, 75, 78, 83]]
    write_wav(MUSIC_DIR / "course_citadel.wav", render_track(146, 8, cit_bass, cit_lead, cit_chords), -6.0)

    # 4. gauntlet_clear.wav (celebratory fanfare)
    fanfare_notes = [(60, 0.0, 0.16), (64, 0.14, 0.16), (67, 0.28, 0.16), (72, 0.42, 0.45), (71, 0.90, 0.18), (72, 1.08, 0.18), (76, 1.26, 0.80)]
    buf = np.zeros(int(2.4 * SAMPLE_RATE), dtype=np.float32)
    for note, start_s, dur_s in fanfare_notes:
        st = int(start_s * SAMPLE_RATE)
        s = fm_note(dur_s, midi_to_hz(note), mod_ratio=2.0, mod_index=1.8, decay=2.4) + 0.4 * fm_note(dur_s, midi_to_hz(note - 12), 1.0, 1.2, 2.4)
        end = min(len(buf), st + len(s))
        buf[st:end] += s[: end - st]
    write_wav(MUSIC_DIR / "gauntlet_clear.wav", buf, -6.0)


def generate_sfx() -> None:
    # Loops (-4.0 dB)
    # 1. marble_roll_loop.wav (1.0 s seamless periodic rolling rumble)
    t_roll = np.arange(SAMPLE_RATE, dtype=np.float32) / SAMPLE_RATE
    roll_base = np.sin(2.0 * np.pi * 78.0 * t_roll) * 0.45 + np.sin(2.0 * np.pi * 156.0 * t_roll) * 0.25
    roll_noise = lowpass(noise_burst(1.0, seed=31), 0.16) * (0.65 + 0.35 * np.sin(2.0 * np.pi * 9.0 * t_roll))
    roll = roll_base + roll_noise * 0.6
    write_wav(SFX_DIR / "marble_roll_loop.wav", roll, -4.0)

    # 2. gust_wind_loop.wav (1.5 s seamless filtered wind)
    t_wind = np.arange(int(1.5 * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    wind = lowpass(noise_burst(1.5, seed=32), 0.10) * (0.75 + 0.25 * np.sin(2.0 * np.pi * (t_wind / 1.5)))
    write_wav(SFX_DIR / "gust_wind_loop.wav", wind, -4.0)

    # Collisions & Surfaces (-0.7 dB)
    # 3. wall_clack.wav
    t = np.arange(int(0.09 * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    clack = fm_note(0.09, 320.0, 1.5, 2.5, 38.0) + noise_burst(0.09, 41) * np.exp(-65.0 * t) * 0.5
    write_wav(SFX_DIR / "wall_clack.wav", clack, -0.7)

    # 4. ram_clang.wav
    clang = fm_note(0.28, 460.0, 1.414, 4.5, 11.0) + fm_note(0.28, 720.0, 2.71, 3.0, 14.0) * 0.7
    write_wav(SFX_DIR / "ram_clang.wav", clang, -0.7)

    # 5. bounce_catapult.wav
    t_cat = np.arange(int(0.26 * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    freq_cat = 220.0 + 540.0 * (1.0 - np.exp(-9.0 * t_cat))
    cat = np.sin(2.0 * np.pi * np.cumsum(freq_cat) / SAMPLE_RATE) * np.exp(-8.5 * t_cat)
    write_wav(SFX_DIR / "bounce_catapult.wav", cat, -0.7)

    # 6. boost_whoosh.wav
    t_bst = np.arange(int(0.32 * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    n_bst = lowpass(noise_burst(0.32, 44), 0.22) * np.sin(np.pi * t_bst / 0.32)
    swp = np.sin(2.0 * np.pi * np.cumsum(300.0 + 700.0 * (t_bst / 0.32)) / SAMPLE_RATE) * np.exp(-6.0 * t_bst) * 0.55
    write_wav(SFX_DIR / "boost_whoosh.wav", n_bst + swp, -0.7)

    # 7. crumble_crack.wav
    t_cr = np.arange(int(0.22 * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    cr = noise_burst(0.22, 45) * (np.exp(-22.0 * t_cr) + 0.6 * np.exp(-35.0 * np.maximum(0.0, t_cr - 0.08)))
    write_wav(SFX_DIR / "crumble_crack.wav", cr, -0.7)

    # 8. slime_dissolve.wav
    t_sl = np.arange(int(0.35 * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    bub = np.sin(2.0 * np.pi * np.cumsum(520.0 * np.exp(-4.5 * t_sl) + 120.0 * np.sin(2.0 * np.pi * 24.0 * t_sl)) / SAMPLE_RATE)
    slime = bub * np.exp(-6.5 * t_sl) * 0.6 + lowpass(noise_burst(0.35, 46), 0.3) * np.exp(-7.0 * t_sl) * 0.5
    write_wav(SFX_DIR / "slime_dissolve.wav", slime, -0.7)

    # Player Actions & Hazards (-0.7 dB)
    # 9. pulse_hop.wav
    t_hop = np.arange(int(0.14 * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    hop = np.sin(2.0 * np.pi * np.cumsum(340.0 + 480.0 * (t_hop / 0.14)) / SAMPLE_RATE) * np.exp(-14.0 * t_hop)
    write_wav(SFX_DIR / "pulse_hop.wav", hop, -0.7)

    # 10. brake_hum.wav
    t_brk = np.arange(int(0.18 * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    brk = np.sin(2.0 * np.pi * np.cumsum(280.0 - 150.0 * (t_brk / 0.18)) / SAMPLE_RATE) * np.exp(-10.0 * t_brk)
    write_wav(SFX_DIR / "brake_hum.wav", brk, -0.7)

    # 11. marble_shatter.wav
    t_sh = np.arange(int(0.36 * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    sh = np.zeros_like(t_sh)
    for idx, f in enumerate((1180.0, 1640.0, 2190.0, 2740.0)):
        off = int(idx * 0.025 * SAMPLE_RATE)
        nt = fm_note(0.36 - idx * 0.025, f, 1.37, 2.2, 12.0)
        end = min(len(sh), off + len(nt))
        sh[off:end] += nt[: end - off] * 0.45
    sh += noise_burst(0.36, 49) * np.exp(-14.0 * t_sh) * 0.5
    write_wav(SFX_DIR / "marble_shatter.wav", sh, -0.7)

    # 12. abyss_fall_whistle.wav
    t_ab = np.arange(int(0.45 * SAMPLE_RATE), dtype=np.float32) / SAMPLE_RATE
    ab_freq = 780.0 * np.exp(-3.2 * t_ab) + 140.0
    ab = np.sin(2.0 * np.pi * np.cumsum(ab_freq) / SAMPLE_RATE) * np.exp(-3.5 * t_ab)
    write_wav(SFX_DIR / "abyss_fall_whistle.wav", ab, -0.7)

    # 13. shield_absorb.wav
    shd = fm_note(0.25, 587.3, 1.5, 2.0, 10.0) + fm_note(0.25, 880.0, 2.0, 1.4, 12.0) * 0.7
    write_wav(SFX_DIR / "shield_absorb.wav", shd, -0.7)

    # Progression & UI (-0.7 dB)
    # 14. shard_pickup.wav
    pk = np.zeros(int(0.24 * SAMPLE_RATE), dtype=np.float32)
    n1 = fm_note(0.12, midi_to_hz(76), 2.0, 1.3, 14.0)
    n2 = fm_note(0.16, midi_to_hz(83), 2.0, 1.3, 10.0)
    pk[: len(n1)] += n1
    pk[int(0.07 * SAMPLE_RATE) : int(0.07 * SAMPLE_RATE) + len(n2)] += n2
    write_wav(SFX_DIR / "shard_pickup.wav", pk, -0.7)

    # 15. goal_fanfare.wav
    gf = np.zeros(int(0.55 * SAMPLE_RATE), dtype=np.float32)
    for idx, m in enumerate((72, 76, 79, 84)):
        st = int(idx * 0.085 * SAMPLE_RATE)
        nt = fm_note(0.25, midi_to_hz(m), 2.0, 1.4, 7.5)
        end = min(len(gf), st + len(nt))
        gf[st:end] += nt[: end - st]
    write_wav(SFX_DIR / "goal_fanfare.wav", gf, -0.7)

    # 16. clock_tick_urgent.wav
    tk = fm_note(0.06, 1320.0, 1.0, 1.8, 55.0)
    write_wav(SFX_DIR / "clock_tick_urgent.wav", tk, -0.7)

    # 17. course_clear_chime.wav
    cc = (
        fm_note(0.45, midi_to_hz(72), 2.0, 1.2, 5.0)
        + fm_note(0.45, midi_to_hz(76), 2.0, 1.2, 5.0)
        + fm_note(0.45, midi_to_hz(79), 2.0, 1.2, 5.0)
        + fm_note(0.45, midi_to_hz(86), 2.0, 1.2, 5.0)
    )
    write_wav(SFX_DIR / "course_clear_chime.wav", cc, -0.7)

    # 18. ui_tap.wav
    tap = fm_note(0.055, 680.0, 1.5, 1.4, 65.0)
    write_wav(SFX_DIR / "ui_tap.wav", tap, -0.7)


def main() -> None:
    generate_music()
    generate_sfx()
    print(f"Generated {len(list(MUSIC_DIR.glob('*.wav')))} music + {len(list(SFX_DIR.glob('*.wav')))} sfx wav files.")


if __name__ == "__main__":
    main()
