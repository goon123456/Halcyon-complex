"""python tools/film.py FOLDER NAME OUT.mp4 : puts the sound to a film made by DevShots ("film NAME"). Needs numpy and ffmpeg.
FOLDER is run-shots/film. RECORDED=folder of .ogg files uses those instead of the mod's own of the same name. Vanilla sounds come out of the asset cache that the build has already filled."""
import json, os, subprocess, sys, wave
import numpy as np
SR = 48000; folder, name, out = sys.argv[1:4]; HERE = os.path.dirname(os.path.abspath(__file__)); CACHE = os.path.expanduser("~/.gradle/caches/neoformruntime/assets")
index = json.load(open(os.path.join(CACHE, "indexes", sorted(os.listdir(CACHE+"/indexes"))[-1])))["objects"]; loaded = {}
VOICE = ("ending_scream", "ending_drown", "ending_squeezed", "ending_choke", "ending_breath", "stomach_scream", "ending_digest", "fit_scream")   # one throat: the next one stops the last
def load(id):
    if id not in loaded:
        space, path = id.split(":"); file = f"{HERE}/../src/main/resources/assets/{space}/sounds/{path}.ogg"; key = f"{space}/sounds/{path}.ogg"
        real = f"{os.environ.get('RECORDED', '')}/{path}.ogg"
        if space == "halcyon" and os.path.exists(real): file = real
        if not os.path.exists(file): file = f"{CACHE}/objects/{index[key]['hash'][:2]}/{index[key]['hash']}" if key in index else None
        loaded[id] = None if file is None else np.frombuffer(subprocess.run(["ffmpeg","-loglevel","error","-i",file,"-ac","1","-ar",str(SR),"-f","f32le","-"], capture_output=True, check=True).stdout, np.float32)
        if file is None: print("not found:", id)
    return loaded[id]
rows = [l.split() for l in open(f"{folder}/{name}.txt")]; loud = {}
for r in rows:
    if r[1] == "~": loud.setdefault(r[2], []).append((int(r[0]), float(r[3])))
rows = [r for r in rows if r[1] != "~" and "/music/" not in r[1] and ":music/" not in r[1]]; total = int(rows[-1][0]); n = int(total/30*SR); mix = np.zeros((n, 2)); voices = []
for r in rows[:-1]:
    x = load(r[1])
    if x is None or not len(x): continue
    i = int(int(r[0])/30*SR); vol, pitch, far, right, reach = (float(v) for v in r[2:7])
    x = np.interp(np.arange(0, len(x)-1, max(.5,min(2,pitch))), np.arange(len(x)), x)
    if r[7] == "true": x = np.tile(x, 1+(n-i)//len(x))
    x = x[:n-i]; near = max(0, 1-far/(reach*max(1,vol)))
    if len(r) > 8 and r[8] in loud: # it was followed from picture to picture
        at, v = zip(*[(a, b) for a, b in loud[r[8]] if a >= int(r[0])] or [(int(r[0]), vol)]); x = x*np.minimum(1, np.interp(np.arange(len(x))+i, np.array(at)/30*SR, v))*near
    else: x = x*min(1,vol)*near
    del r[8:]; voice = any(v in r[1] for v in VOICE); pan = right*.6
    if voice: voices.append(i)
    mix[i:i+len(x)] += (x[:,None]*[np.sqrt((1-pan)/2), np.sqrt((1+pan)/2)]*(1.5 if voice else 1)) if not voice else 0
    if voice: r.append((i, x*1.5, pan))
for k, r in enumerate([r for r in rows[:-1] if len(r) > 8]):
    i, x, pan = r[8]; end = voices[k+1]-i if k+1 < len(voices) else len(x)
    x = x[:max(end,0)].copy(); f = min(len(x), 400)
    if f: x[-f:] *= np.linspace(1,0,f)
    mix[i:i+len(x)] += x[:,None]*[np.sqrt((1-pan)/2), np.sqrt((1+pan)/2)]
mix = np.tanh(mix*1.5)*.89; f = f"{folder}/{name}.wav"
with wave.open(f, "wb") as w: w.setnchannels(2); w.setsampwidth(2); w.setframerate(SR); w.writeframes((mix*32767).astype("<i2").tobytes())
subprocess.run(["ffmpeg","-y","-loglevel","error","-i",f"{folder}/{name}.mkv","-i",f,"-vf","scale=1280:720:flags=lanczos","-c:v","libx264","-preset","slow","-crf","21","-pix_fmt","yuv420p","-c:a","aac","-b:a","192k","-movflags","+faststart","-shortest",out], check=True)
print(name, f"{total/30:.1f} s", len(rows)-1, "sounds, loudest", round(float(np.abs(mix).max()),2))
