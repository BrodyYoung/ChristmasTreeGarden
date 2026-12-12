"""生成圣诞树花园应用所需的短音效（单声道 16bit PCM WAV）。"""
import math
import os
import random
import struct
import wave

OUT_DIR = os.path.join(
    os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
    "app", "src", "main", "assets", "audio",
)
SR = 44100


def write_wav(name, samples):
    os.makedirs(OUT_DIR, exist_ok=True)
    peak = max(1e-6, max(abs(s) for s in samples))
    norm = 0.85 / peak
    data = b"".join(
        struct.pack("<h", int(max(-1.0, min(1.0, s * norm)) * 32767)) for s in samples
    )
    with wave.open(os.path.join(OUT_DIR, name), "wb") as fp:
        fp.setnchannels(1)
        fp.setsampwidth(2)
        fp.setframerate(SR)
        fp.writeframes(data)


def silence(seconds):
    return [0.0] * int(SR * seconds)


def bell(duration=2.2, base=880.0, partials=(1.0, 2.01, 2.98, 4.07, 5.43), decay=2.6):
    total = int(SR * duration)
    out = [0.0] * total
    for index, ratio in enumerate(partials):
        freq = base * ratio
        amp = 1.0 / (1.0 + index * 1.3)
        for i in range(total):
            t = i / SR
            env = math.exp(-decay * t) * (1.0 - math.exp(-260.0 * t))
            out[i] += amp * env * math.sin(2 * math.pi * freq * t)
    return out


def noise_burst(duration, decay, lowpass=0.35, seed=7):
    rng = random.Random(seed)
    total = int(SR * duration)
    out = []
    last = 0.0
    for i in range(total):
        t = i / SR
        value = rng.uniform(-1.0, 1.0)
        last = last + lowpass * (value - last)
        out.append(last * math.exp(-decay * t))
    return out


def mix(*layers):
    length = max(len(layer) for layer in layers)
    out = [0.0] * length
    for layer in layers:
        for i, value in enumerate(layer):
            out[i] += value
    return out


def gain(samples, factor):
    return [s * factor for s in samples]


def water_sound():
    rng = random.Random(11)
    duration = 1.5
    total = int(SR * duration)
    out = []
    last = 0.0
    for i in range(total):
        t = i / SR
        value = rng.uniform(-1.0, 1.0)
        last = last + 0.22 * (value - last)
        wobble = 0.55 + 0.45 * math.sin(2 * math.pi * 7.0 * t)
        env = math.exp(-1.5 * t) * wobble
        out.append(last * env)
    bubbles = [0.0] * total
    for k in range(9):
        start = int(SR * (0.06 + 0.14 * k))
        freq = 700.0 + 180.0 * k
        for i in range(start, min(total, start + int(SR * 0.09))):
            t = (i - start) / SR
            bubbles[i] += 0.5 * math.exp(-38.0 * t) * math.sin(2 * math.pi * freq * t)
    return mix(out, bubbles)


def rustle_sound():
    rng = random.Random(23)
    total = int(SR * 0.85)
    out = []
    last = 0.0
    for i in range(total):
        t = i / SR
        value = rng.uniform(-1.0, 1.0)
        last = last + 0.5 * (value - last)
        env = math.sin(math.pi * min(1.0, t / 0.85)) ** 1.4
        out.append(last * env)
    return out


def candy_sound():
    total = int(SR * 0.4)
    out = [0.0] * total
    for i in range(total):
        t = i / SR
        out[i] = 0.8 * math.exp(-16.0 * t) * math.sin(2 * math.pi * 520.0 * t)
        out[i] += 0.5 * math.exp(-42.0 * t) * math.sin(2 * math.pi * 1180.0 * t)
    return mix(out, gain(noise_burst(0.4, 60.0, 0.6, 5), 0.35))


def plant_sound():
    total = int(SR * 0.6)
    out = [0.0] * total
    for i in range(total):
        t = i / SR
        out[i] = 0.8 * math.exp(-13.0 * t) * math.sin(2 * math.pi * 210.0 * t)
    return mix(out, gain(noise_burst(0.6, 34.0, 0.18, 3), 0.8))


def arpeggio():
    notes = [1046.5, 1318.5, 1568.0]
    total = int(SR * 1.5)
    out = [0.0] * total
    for index, freq in enumerate(notes):
        start = int(SR * 0.10 * index)
        for i in range(start, total):
            t = (i - start) / SR
            env = math.exp(-3.4 * t) * (1.0 - math.exp(-320.0 * t))
            out[i] += 0.55 * env * math.sin(2 * math.pi * freq * t)
            out[i] += 0.2 * env * math.sin(2 * math.pi * freq * 2.01 * t)
    return out


def gingerbread_sound():
    total = int(SR * 0.55)
    out = [0.0] * total
    for i in range(total):
        t = i / SR
        out[i] = 0.9 * math.exp(-17.0 * t) * math.sin(2 * math.pi * 330.0 * t)
        out[i] += 0.4 * math.exp(-26.0 * t) * math.sin(2 * math.pi * 495.0 * t)
    return mix(out, gain(noise_burst(0.3, 55.0, 0.25, 9), 0.5))


def main():
    write_wav("bell.wav", bell(2.2, 880.0))
    write_wav("chime_ball.wav", bell(1.4, 1320.0, (1.0, 2.4, 3.9, 5.6), 4.2))
    write_wav("chime_star.wav", arpeggio())
    write_wav("chime_gingerbread.wav", gingerbread_sound())
    write_wav("water.wav", water_sound())
    write_wav("rustle.wav", rustle_sound())
    write_wav("candy.wav", candy_sound())
    write_wav("plant.wav", plant_sound())
    print("written to", OUT_DIR)


if __name__ == "__main__":
    main()
