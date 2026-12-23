#!/usr/bin/env python3
"""Generates the offline voice packs used by the app (assets/voice/*.pack).

Pack layout: 4-byte big-endian header length, JSON header, then 8-bit mu-law mono audio.
Header: {"rate":16000,"clips":{"id":[offset,length],...}}

Usage: make_voice.py <ne-model.onnx> <en-model.onnx> <out-dir>
Makes four voices per language: ne.pack, ne2.pack ... en4.pack. A file that is already there is kept.
To use a real voice artist instead: record every id printed by --list as a WAV and pack them the same way.
"""
import json, struct, sys, os
import numpy as np

NE = """शून्य एक दुई तीन चार पाँच छ सात आठ नौ दश एघार बाह्र तेह्र चौध पन्ध्र सोह्र सत्र अठार उन्नाइस
बीस एक्काइस बाइस तेइस चौबीस पच्चीस छब्बीस सत्ताइस अट्ठाइस उनन्तीस तीस एकतीस बत्तीस तेत्तीस चौँतीस पैँतीस छत्तीस सैँतीस अठतीस उनन्चालीस
चालीस एकचालीस बयालीस त्रिचालीस चवालीस पैँतालीस छयालीस सतचालीस अठचालीस उनन्चास पचास एकाउन्न बाउन्न त्रिपन्न चउन्न पचपन्न छपन्न सन्ताउन्न अन्ठाउन्न उनन्साठी
साठी एकसट्ठी बयसट्ठी त्रिसट्ठी चौंसट्ठी पैंसट्ठी छयसट्ठी सतसट्ठी अठसट्ठी उनन्सत्तरी सत्तरी एकहत्तर बहत्तर त्रिहत्तर चौहत्तर पचहत्तर छयहत्तर सतहत्तर अठहत्तर उनासी
असी एकासी बयासी त्रियासी चौरासी पचासी छयासी सतासी अठासी उनान्नब्बे नब्बे एकान्नब्बे बयान्नब्बे त्रियान्नब्बे चौरान्नब्बे पन्चान्नब्बे छयान्नब्बे सन्तान्नब्बे अन्ठान्नब्बे उनान्सय""".split()
assert len(NE) == 100
ones = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split()
tens = "_ _ twenty thirty forty fifty sixty seventy eighty ninety".split()
EN = [ones[n] if n < 20 else tens[n // 10] + ("" if n % 10 == 0 else " " + ones[n % 10]) for n in range(100)]

def ne_clips():
    c = {f"n{i}": NE[i] for i in range(100)}
    c |= {f"s{i}": NE[i] + " सय" for i in range(1, 10)}
    c |= {f"h{i}": NE[i] + " हजार" for i in range(1, 100)}
    c |= {f"l{i}": NE[i] + " लाख" for i in range(1, 100)}
    c |= {f"c{i}": NE[i] + " करोड" for i in range(1, 11)}
    c |= {"rs": "रुपैयाँ", "paisa": "पैसा", "recv": "प्राप्त भयो।", "sent": "पठाइयो।",
          "priv_recv": "भुक्तानी प्राप्त भयो।", "priv_sent": "भुक्तानी पठाइयो।"}
    for k, w in dict(esewa="ई सेवा", khalti="खल्ती", imepay="आई एम ई पे", fonepay="फोन पे", bank="बैंक").items():
        c[f"in_{k}"] = w + "मा"; c[f"out_{k}"] = w + "बाट"
    return c

def en_clips():
    c = {f"n{i}": EN[i] for i in range(100)}
    c |= {"hundred": "hundred", "thousand": "thousand", "lakh": "lakh", "crore": "crore",
          "rs": "rupees", "paisa": "paisa", "recv": "Received", "sent": "Sent",
          "priv_recv": "Payment received.", "priv_sent": "Payment sent."}
    for k, w in dict(esewa="ee say wah", khalti="khal tee", imepay="I M E pay", fonepay="phone pay", bank="bank").items():
        c[f"in_{k}"] = "in " + w; c[f"out_{k}"] = "from " + w
    return c

def trim(a, rate):
    win = rate // 100
    e = np.sqrt(np.convolve(a * a, np.ones(win) / win, "same"))
    idx = np.where(e > max(e.max() * 0.025, 1e-4))[0]
    a = a[max(0, idx[0] - win):min(len(a), idx[-1] + 2 * win)].copy()
    f = min(win // 2, len(a) // 4)
    a[:f] *= np.linspace(0, 1, f); a[-2 * f:] *= np.linspace(1, 0, 2 * f)
    return a

def loud(a):
    """Even loudness with a soft limiter, so a phone speaker carries across a shop."""
    act = a[np.abs(a) > np.abs(a).max() * 0.05]
    a = a / (np.sqrt(np.mean(act ** 2)) + 1e-9) * 0.24
    return np.tanh(a * 1.15) * 0.97

def mulaw(a):
    x = np.clip(a, -1, 1); y = np.sign(x) * np.log1p(255 * np.abs(x)) / np.log(256)
    return np.round((y + 1) * 127.5).astype(np.uint8)

def synth(voice, text, speaker, length, tries=3):
    from piper import SynthesisConfig
    outs = []
    for _ in range(tries):
        cfg = SynthesisConfig(speaker_id=speaker, noise_scale=0.4, noise_w_scale=0.35, length_scale=length, normalize_audio=True)
        outs.append(trim(np.concatenate([c.audio_float_array for c in voice.synthesize(text, syn_config=cfg)]), voice.config.sample_rate))
    return sorted(outs, key=len)[len(outs) // 2]   # median length = most typical take

def deepen(a, rate):
    """A lower, larger-sounding voice at the same speed. Needs ffmpeg with rubberband."""
    import subprocess
    k = 0.87   # part of the drop moves the whole voice, the rest only the pitch, so words stay clear
    f = f"asetrate={int(rate * k)},aresample={rate},rubberband=pitch=0.74:formant=preserved:tempo={1 / k:.3f}"
    raw = ["-f", "f32le", "-ar", str(rate), "-ac", "1"]
    # silence on both sides, or the filter eats the start and end of short words
    a = np.concatenate([np.zeros(rate // 5), a, np.zeros(rate // 5)]).astype("<f4")
    o = subprocess.run(["ffmpeg", "-loglevel", "error", *raw, "-i", "-", "-af", f, *raw, "-"], input=a.tobytes(), stdout=subprocess.PIPE, check=True)
    return trim(np.frombuffer(o.stdout, "<f4").astype(float), rate)

# speaker number in the model, pace (higher is slower), made deeper
VOICES = {"ne": [(0, 0.88, False), (11, 0.88, False), (8, 0.88, False), (8, 0.88, True)],
          "en": [(0, 1.12, False), (108, 1.12, False), (360, 1.12, False), (342, 1.12, False)]}

def pack(voice, clips, speaker, length, path, deep=False):
    head, blob, off, rate = {}, [], 0, voice.config.sample_rate
    for k, t in clips.items():
        stretch = 1.25 if len(t) <= 6 else 1.0   # one short word alone comes out rushed
        a = synth(voice, t, speaker, length * stretch)
        m = mulaw(loud(deepen(a, rate) if deep else a))
        head[k] = [off, len(m)]; blob.append(m.tobytes()); off += len(m)
    h = json.dumps({"rate": rate, "clips": head}, separators=(",", ":")).encode()
    with open(path, "wb") as f:
        f.write(struct.pack(">I", len(h)) + h + b"".join(blob))
    d = np.array([v[1] for v in head.values()]) / rate
    print(path, len(clips), "clips", round(off / 1e6, 2), "MB; seconds min/median/max", d.min(), np.median(d), d.max())
    print(sorted((round(v[1] / rate, 2), k) for k, v in head.items())[:6], sorted((round(v[1] / rate, 2), k) for k, v in head.items())[-6:])

if __name__ == "__main__":
    if "--list" in sys.argv:
        for l, c in (("ne", ne_clips()), ("en", en_clips())):
            for k, t in c.items(): print(l, k, t, sep="\t")
        sys.exit()
    from piper import PiperVoice
    ne, en, out = sys.argv[1:4]
    os.makedirs(out, exist_ok=True)
    for lang, model, clips in (("ne", ne, ne_clips()), ("en", en, en_clips())):
        voice = PiperVoice.load(model)
        for n, (speaker, pace, deep) in enumerate(VOICES[lang], 1):
            path = f"{out}/{lang}{n if n > 1 else ''}.pack"
            if not os.path.exists(path): pack(voice, clips, speaker, pace, path, deep)
