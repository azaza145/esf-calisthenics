"""Records the welcome sentences with ElevenLabs, one voice for each level of the app.

    python tools/welcome/voices.py                 shows what would be recorded, and how many credits it takes
    python tools/welcome/voices.py --record        records what is still missing

Recording needs an ElevenLabs account with a commercial licence (the Starter plan has one, the free plan doesn't) and its
API key in the environment variable ELEVENLABS_API_KEY. The key is only sent to ElevenLabs: never write it in this
project, in a message or in a chat. Only the sentences below leave the computer, never an athlete's name.
"""
import json
import os
import pathlib
import re
import sys
import urllib.error
import urllib.request

ROOT = pathlib.Path(__file__).resolve().parents[2]
LINES = ROOT / "core/domain/src/commonMain/kotlin/com/esf/calisthenics/core/domain/story/WelcomeLines.kt"
OUT = ROOT / "app/src/main/assets/voice"
MODEL = "eleven_multilingual_v2"  # one credit for each letter

# Default voices of ElevenLabs. stability: lower is livelier. style: higher is more dramatic.
CAST = {
    "beginner": {"name": "Matilda", "id": "XrExE9yKIg1WjnnlVkGX", "why": "warm and friendly", "stability": 0.50, "style": 0.20, "speed": 0.97},
    "intermediate": {"name": "Liam", "id": "TX3LPaxmHKxFdv7VOQHJ", "why": "young and full of energy", "stability": 0.40, "style": 0.35, "speed": 1.02},
    "advanced": {"name": "Callum", "id": "N2lVS1w4EtoT3dr4eOWO", "why": "intense, a little rough", "stability": 0.42, "style": 0.40, "speed": 0.98},
    "legend": {"name": "Brian", "id": "nPczCjzI2devNBz1zQrb", "why": "deep and calm, like a film trailer", "stability": 0.55, "style": 0.45, "speed": 0.90},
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


def record(voice, text, key):
    settings = {"stability": voice["stability"], "similarity_boost": 0.8, "style": voice["style"], "speed": voice["speed"], "use_speaker_boost": True}
    request = urllib.request.Request(
        f"https://api.elevenlabs.io/v1/text-to-speech/{voice['id']}?output_format=mp3_44100_64",
        json.dumps({"text": text, "model_id": MODEL, "voice_settings": settings}).encode(),
        {"xi-api-key": key, "Content-Type": "application/json", "Accept": "audio/mpeg"},
    )
    with urllib.request.urlopen(request, timeout=60) as answer:
        return answer.read()


def main():
    wanted = [(level, name, text) for level in CAST for name, text in sentences(level).items()]
    missing = [w for w in wanted if not (OUT / w[0] / f"{w[1]}.mp3").exists()]
    for level, voice in CAST.items():
        print(f"{level}: {voice['name']}, {voice['why']}. {len(sentences(level))} sentences.")
    print(f"{len(missing)} of {len(wanted)} still to record, about {sum(len(t) for _, _, t in missing)} credits.")
    if "--record" not in sys.argv:
        return
    key = os.environ.get("ELEVENLABS_API_KEY", "").strip()
    if not key:
        sys.exit("Put your key in ELEVENLABS_API_KEY first.")
    for level, name, text in missing:
        try:
            sound = record(CAST[level], text, key)
        except urllib.error.HTTPError as e:
            sys.exit(f"ElevenLabs refused {level}/{name}: {e.code} {e.read()[:300].decode('utf-8', 'replace')}")
        file = OUT / level / f"{name}.mp3"
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_bytes(sound)
        print("recorded", file.relative_to(ROOT))


if __name__ == "__main__":
    main()
