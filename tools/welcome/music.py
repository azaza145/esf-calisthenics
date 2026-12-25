"""Makes the four welcome themes, one per level. Everything is computed here: no samples, no other people's music.

    pip install numpy        (ffmpeg must be installed too)
    python tools/welcome/music.py

Each theme opens with two seconds on its own, then stays calm under the welcome voice, and fades out.
"""
import pathlib
import subprocess
import wave

import numpy as np

RATE = 44_100
LENGTH = 14.0
OUT = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/assets/music"
rng = np.random.default_rng(7)


def hz(note):
    return 440 * 2 ** ((note - 69) / 12)


def clock(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def band(x, low=0.0, high=20_000.0):
    spectrum = np.fft.rfft(x)
    f = np.fft.rfftfreq(len(x), 1 / RATE)
    gain = 1 / (1 + (f / high) ** 6)
    if low:
        gain /= 1 + (low / np.maximum(f, 1)) ** 6
    return np.fft.irfft(spectrum * gain, len(x))


def noise(seconds):
    return rng.standard_normal(int(seconds * RATE))


# --- instruments ----------------------------------------------------------------------------------

def pluck(note, seconds=1.4):
    """A thumb piano: a soft sine with a short bright start."""
    t = clock(seconds)
    f = hz(note)
    return (np.sin(2 * np.pi * f * t) * np.exp(-3.2 * t) + 0.3 * np.sin(2 * np.pi * 3.01 * f * t) * np.exp(-11 * t)) * np.minimum(1, t * 400)


def bell(note, seconds=2.6):
    t = clock(seconds)
    f = hz(note)
    return sum(g * np.sin(2 * np.pi * f * k * t) * np.exp(-d * t) for k, g, d in ((1, 1, 1.6), (2.76, 0.4, 3), (5.4, 0.2, 6))) * np.minimum(1, t * 600)


def pad(note, seconds, bright=1200, attack=0.6):
    """Five slightly detuned voices, like a small string section."""
    t = clock(seconds)
    voices = sum(2 * ((t * hz(note + c) + rng.random()) % 1) - 1 for c in (-0.1, -0.04, 0, 0.05, 0.11)) / 5
    shape = np.minimum(1, t / attack) * np.minimum(1, (seconds - t) / min(1.0, seconds / 2))
    return band(voices, 60, bright) * shape


def choir(note, seconds):
    """A wordless "ah": a pad heard through the two resonances of an open mouth."""
    raw = pad(note, seconds, 4000, 0.9)
    return band(raw, 550, 900) * 1.6 + band(raw, 1000, 1300) * 0.9 + band(raw, 80, 400) * 0.5


def brass(note, seconds):
    t = clock(seconds)
    x = sum(np.sin(2 * np.pi * hz(note) * k * t * (1 + 0.0004 * k)) / k * np.exp(-0.35 * k * np.exp(-t * 7)) for k in range(1, 9))
    return np.tanh(1.3 * x) * np.minimum(1, t / 0.07) * np.minimum(1, (seconds - t) / 0.35)


def bass(note, seconds):
    t = clock(seconds)
    return np.tanh(2.4 * np.sin(2 * np.pi * hz(note) * t)) * np.minimum(1, t * 120) * np.exp(-1.2 * t) * np.clip((seconds - t) * 25, 0, 1)


def kick(seconds=0.45):
    t = clock(seconds)
    return np.tanh(2 * np.sin(2 * np.pi * (47 * t + 5.2 * (1 - np.exp(-28 * t))))) * np.exp(-7 * t)


def taiko(seconds=1.8):
    t = clock(seconds)
    skin = np.sin(2 * np.pi * (58 * t + 3 * (1 - np.exp(-18 * t)))) * np.exp(-3.2 * t)
    return np.tanh(2.2 * skin) + 0.35 * band(noise(seconds), 80, 1500) * np.exp(-28 * t)


def shaker(seconds=0.09):
    return band(noise(seconds), 5000) * np.hanning(int(seconds * RATE))


def clap(seconds=0.35):
    t = clock(seconds)
    return band(noise(seconds), 900, 6500) * sum(np.where(t >= s, np.exp(-(t - s) * d), 0) for s, d in ((0, 90), (0.012, 90), (0.026, 18)))


def swell(seconds):
    """Air that rises into the next moment."""
    t = clock(seconds) / seconds
    return band(noise(seconds), 700, 7000) * t ** 3


# --- mixing ---------------------------------------------------------------------------------------

class Mix:
    def __init__(self):
        n = int((LENGTH + 4) * RATE)
        self.left, self.right, self.room = np.zeros(n), np.zeros(n), np.zeros(n)

    def add(self, sound, at, gain=1.0, pan=0.0, room=0.0):
        i = int(at * RATE)
        sound = sound[: len(self.left) - i]
        j = i + len(sound)
        self.left[i:j] += sound * gain * min(1, 1 - pan)
        self.right[i:j] += sound * gain * min(1, 1 + pan)
        self.room[i:j] += sound * gain * room

    def save(self, name):
        tail = clock(2.4)
        sides = []
        for dry in (self.left, self.right):
            echo = band(rng.standard_normal(len(tail)), 200, 5000) * np.exp(-2.8 * tail)
            size = len(dry) + len(echo)
            wet = np.fft.irfft(np.fft.rfft(self.room, size) * np.fft.rfft(echo, size), size)[:len(dry)]
            sides.append(dry + wet * 0.35 / np.sqrt(np.sum(echo ** 2)))
        sound = np.stack(sides, 1)[: int(LENGTH * RATE)]
        t = clock(LENGTH)
        sound *= (np.clip((LENGTH - t) / 4, 0, 1) ** 1.5)[:, None]  # nothing ends suddenly
        sound = np.tanh(0.17 * sound / np.sqrt(np.mean(sound ** 2)))  # the same loudness for the four themes
        wav = OUT / f"{name}.wav"
        with wave.open(str(wav), "wb") as f:
            f.setnchannels(2)
            f.setsampwidth(2)
            f.setframerate(RATE)
            f.writeframes((sound * 32767).astype("<i2").tobytes())
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "3", OUT / f"{name}.ogg"], check=True)
        wav.unlink()


# --- the four themes ------------------------------------------------------------------------------

def beginner():
    """First light: D major, slow and warm, a thumb piano over strings."""
    m, beat = Mix(), 60 / 84
    chords = [(50, 57, 62, 66), (47, 54, 62, 66), (43, 55, 59, 62), (45, 57, 61, 64), (50, 57, 62, 66)]
    melody = [(0, 74), (1, 78), (1.5, 81), (2.5, 78), (4, 74), (5, 78), (5.5, 83), (6.5, 81), (8, 79), (9.5, 78), (10.5, 74), (12, 76), (13.5, 73), (14.5, 76), (16, 74)]
    for k, chord in enumerate(chords):
        for n in chord:
            m.add(pad(n, 4.4 * beat, 900), k * 4 * beat, 0.16, 0.25 * (-1) ** n, 0.5)
        if k:
            m.add(kick(), k * 4 * beat, 0.3)
            m.add(kick(), (k * 4 + 2) * beat, 0.22)
    for at, n in melody:
        m.add(pluck(n), at * beat, 0.42, 0.2 * (-1) ** int(at), 0.45)
        m.add(pluck(n - 12), (at + 0.5) * beat, 0.14, -0.2, 0.5)
    for i in range(8, 40):
        m.add(shaker(), i * beat / 2, 0.10 if i % 2 else 0.05, 0.4)
    m.save("beginner")


def intermediate():
    """On the move: A minor, a steady beat and a quick arpeggio."""
    m, beat = Mix(), 60 / 112
    chords = [(45, 60, 64, 69), (41, 60, 65, 69), (48, 60, 64, 67), (43, 59, 62, 67)]
    for bar in range(7):
        chord, start = chords[bar % 4], bar * 4 * beat
        for n in chord[1:]:
            m.add(pad(n, 4.2 * beat, 1700, 0.15), start, 0.13, 0.3 * (-1) ** n, 0.35)
        for i in range(16):
            note = chord[1:][(i * 2) % 3] + 12 * (1 + (i % 4 == 3))
            m.add(pluck(note, 0.7), start + i * beat / 4, 0.24 if i % 4 == 0 else 0.15, 0.45 * (-1) ** i, 0.3)
        for i in range(4):
            m.add(kick(), start + i * beat, 0.55 if bar else 0.4)
            m.add(shaker(), start + (i + 0.5) * beat, 0.22, 0.25)
            m.add(bass(chord[0] - 12, beat * 0.8), start + (i + 0.5) * beat, 0.34)
        if bar:
            for i in (1, 3):
                m.add(clap(), start + i * beat, 0.3, 0, 0.25)
    m.add(swell(4 * beat), 0, 0.3)
    for at, n in ((4, 76), (5.5, 74), (6.5, 72), (8, 76), (9.5, 79), (10.5, 76), (12, 74), (14, 71), (16, 72)):
        m.add(bell(n, 1.8), at * beat, 0.16, 0.1, 0.5)
    m.save("intermediate")


def advanced():
    """Night run: F sharp minor, half-time drums, deep bass and short brass."""
    m, beat = Mix(), 60 / 140
    roots = [30, 26, 33, 28]
    for bar in range(8):
        root, start = roots[bar % 4], bar * 4 * beat
        minor = bar % 4 == 0
        third = 3 if minor else 4
        for n in (root + 24, root + 24 + third, root + 31, root + 36):
            m.add(pad(n, 4.2 * beat, 1300, 0.05), start, 0.13, 0.35 * (-1) ** n, 0.35)
        for at in (0, 1.5, 2.75) if bar % 2 else (0, 0.75, 2.5):
            m.add(kick(), start + at * beat, 0.65)
            m.add(bass(root + 12, beat * 1.1), start + at * beat, 0.45)
        m.add(clap(), start + 2 * beat, 0.5, 0, 0.35)
        for i in range(8):
            m.add(shaker(), start + i * beat / 2, 0.24 if i % 2 else 0.14, 0.3 * (-1) ** i)
    for at, n, d in ((0, 66, 1.4), (1.5, 69, 0.9), (2.5, 73, 1.6), (8, 66, 1.4), (9.5, 73, 0.9), (10.5, 71, 1.6), (16, 69, 1.4), (17.5, 73, 0.9), (18.5, 78, 2.4), (24, 73, 1.4), (25.5, 71, 0.9), (26.5, 66, 2.4)):
        m.add(brass(n - 12, d * beat), at * beat, 0.24 if at < 4 else 0.14, -0.1, 0.45)
    m.add(taiko(), 0, 0.7, 0, 0.5)
    m.save("advanced")


def legend():
    """The arena: D minor, big drums, a choir and low brass."""
    m, beat = Mix(), 60 / 72
    chords = [(38, 50, 57, 62, 65), (34, 50, 58, 62, 65), (41, 53, 57, 60, 65), (36, 52, 55, 60, 67), (38, 50, 57, 62, 69)]
    for k, chord in enumerate(chords):
        start = k * 4 * beat
        for n in chord[1:]:
            m.add(choir(n, 4.5 * beat), start, 0.42, 0.35 * (-1) ** n, 0.8)
        m.add(brass(chord[0], 3 * beat), start, 0.30, 0, 0.5)
        m.add(brass(chord[0] + 12, 3 * beat), start, 0.16, 0.2, 0.5)
        for at, gain in ((0, 1.0), (1.5, 0.45), (2, 0.7), (3, 0.4), (3.5, 0.55)):
            m.add(taiko(), start + at * beat, gain * (0.8 if k == 0 else 0.5), 0.15 * (-1) ** int(at * 2), 0.6)
    for at, n in ((0.5, 74), (1.5, 77), (2, 81), (4, 82), (5.5, 81), (6, 77), (8, 79), (9.5, 77), (10, 72), (12, 74)):
        m.add(bell(n), at * beat, 0.15, 0.2, 0.9)
    m.save("legend")


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for theme in (beginner, intermediate, advanced, legend):
        theme()
        print(theme.__name__, (OUT / f"{theme.__name__}.ogg").stat().st_size // 1024, "KB")
