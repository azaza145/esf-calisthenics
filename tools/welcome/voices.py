"""Speaks the welcome sentences, one voice for each level of the app. Free, on this computer: no account, no key.

    pip install kokoro-onnx soundfile        (ffmpeg must be installed too)
    python tools/welcome/voices.py FOLDER            only what is missing
    python tools/welcome/voices.py FOLDER --all      everything again

FOLDER holds kokoro-v1.0.onnx and voices-v1.0.bin, from
https://github.com/thewh1teagle/kokoro-onnx/releases/tag/model-files-v1.0
The model is Kokoro-82M, Apache 2.0, allowed in products: https://huggingface.co/hexgrad/Kokoro-82M

A recording made elsewhere can take the place of any file, under the same name.
"""
import pathlib
import re
import subprocess
import sys
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
LINES = ROOT / "core/domain/src/commonMain/kotlin/com/esf/calisthenics/core/domain/story/WelcomeLines.kt"
OUT = ROOT / "app/src/main/assets/voice"

# mix: Kokoro voices and how much of each. pitch: below 1 is deeper. room: how big the place sounds, 0 to 1.
CAST = {
    "beginner": {"mix": {"af_heart": 1.0}, "speed": 0.95, "pitch": 1.0, "room": 0.05},       # warm and close
    "intermediate": {"mix": {"am_puck": 1.0}, "speed": 1.0, "pitch": 1.0, "room": 0.06},     # lively, a training partner
    "advanced": {"mix": {"bm_george": 1.0}, "speed": 0.95, "pitch": 0.95, "room": 0.10},     # a calm British coach
    "legend": {"mix": {"am_fenrir": 0.5, "am_onyx": 0.5}, "speed": 0.92, "pitch": 0.90, "room": 0.24},  # deep, in a hall
}


def sentences(level):
    """The sentences this level can hear: the ones for everybody and its own."""
    found = {}
    for group, body in re.findall(r'= lines\("(\w+)"((?:, "(?:[^"\\]|\\.)*")+)\)', LINES.read_text(encoding="utf-8")):
        if group in CAST and group != level:
            continue
        for i, text in enumerate(re.findall(r'"((?:[^"\\]|\\.)*)"', body), 1):
            found[f"{group}_{i}"] = text
    return found


def finish(raw, rate, cast, out):
    """Pitch, a little room, and the same loudness for every sentence."""
    room, pitch = cast["room"], cast["pitch"]
    chain = [
        f"asetrate={round(rate * pitch)}", "aresample=44100", "apad=pad_dur=0.6", "highpass=f=60",
        "acompressor=threshold=-20dB:ratio=2.5:attack=8:release=160",
        f"aecho=0.9:0.9:43|71|113|167:{room}|{room * 0.8:.3f}|{room * 0.6:.3f}|{room * 0.4:.3f}",
        "loudnorm=I=-16:TP=-1.5:LRA=7", "aresample=44100",
    ]
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", raw, "-af", ",".join(chain), "-ac", "1", "-map_metadata", "-1", "-c:a", "libmp3lame", "-b:a", "64k", out], check=True)


def main():
    import soundfile
    from kokoro_onnx import Kokoro

    models = pathlib.Path(sys.argv[1])
    kokoro = Kokoro(str(models / "kokoro-v1.0.onnx"), str(models / "voices-v1.0.bin"))
    for level, cast in CAST.items():
        voice = sum(share * kokoro.get_voice_style(name) for name, share in cast["mix"].items())
        language = "en-gb" if next(iter(cast["mix"])).startswith("b") else "en-us"
        for name, text in sentences(level).items():
            out = OUT / level / f"{name}.mp3"
            if out.exists() and "--all" not in sys.argv:
                continue
            out.parent.mkdir(parents=True, exist_ok=True)
            # Slower pitch also slows the words down, so they are spoken faster first.
            sound, rate = kokoro.create(text, voice=voice, speed=cast["speed"] / cast["pitch"], lang=language)
            with tempfile.TemporaryDirectory() as folder:
                raw = pathlib.Path(folder) / "raw.wav"
                soundfile.write(raw, sound, rate)
                finish(raw, rate, cast, out)
        print(level, "done")


if __name__ == "__main__":
    main()
