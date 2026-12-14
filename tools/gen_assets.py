#!/usr/bin/env python3
"""Generates the whole resource pack (textures, item models, sounds.json, .ogg sounds).
Everything is procedural and original. Requires: Pillow, ffmpeg (with libvorbis).
Run:  python3 tools/gen_assets.py
"""
import json, os, subprocess, random
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), "..", "resourcepack")
NS = os.path.join(ROOT, "assets", "nightmare_night")
random.seed(1313)

def w(path, data, mode="w"):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, mode) as f:
        f.write(data if isinstance(data, str) else json.dumps(data, indent=2))

# ------------------------------------------------------------------ textures (32x32; rows 0-27 face, 28-31 skin strip)
def noise(img, base, amt=14):
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            if a:
                d = random.randint(-amt, amt)
                px[x, y] = (max(0, min(255, r + d)), max(0, min(255, g + d)), max(0, min(255, b + d)), 255)

def mask(role, skin, draw_fn):
    img = Image.new("RGBA", (32, 32), skin + (255,))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 28, 31, 31], fill=tuple(int(c * 0.7) for c in skin) + (255,))  # skin strip used by other faces
    draw_fn(d)
    noise(img, skin)
    img.save(os.path.join(NS, "textures", "item", f"mask_{role}.png"))

def eyes(d, y, x1=8, x2=22, size=4, col=(255, 230, 80)):
    d.rectangle([x1, y, x1 + size, y + size], fill=col); d.rectangle([x2, y, x2 + size, y + size], fill=col)

def teeth(d, y, x1, x2, col=(230, 225, 205)):
    for x in range(x1, x2, 2): d.rectangle([x, y, x, y + 3], fill=col)

def sasquatch(d):
    d.rectangle([0, 0, 31, 7], fill=(60, 40, 25)); d.rectangle([0, 8, 5, 27], fill=(70, 45, 28)); d.rectangle([26, 8, 31, 27], fill=(70, 45, 28))
    d.rectangle([6, 9, 25, 11], fill=(30, 20, 12)); eyes(d, 12, 9, 20, 3, (255, 200, 60)); d.rectangle([12, 17, 19, 20], fill=(40, 28, 18)); d.rectangle([10, 22, 21, 26], fill=(30, 18, 12)); teeth(d, 22, 11, 21)
def mothman(d):
    d.rectangle([0, 0, 31, 27], fill=(40, 40, 46)); d.line([4, 0, 10, 8], fill=(90, 90, 100), width=1); d.line([27, 0, 21, 8], fill=(90, 90, 100), width=1)
    d.ellipse([3, 9, 14, 22], fill=(220, 20, 20)); d.ellipse([17, 9, 28, 22], fill=(220, 20, 20)); d.ellipse([6, 12, 10, 18], fill=(255, 140, 120)); d.ellipse([20, 12, 24, 18], fill=(255, 140, 120)); d.rectangle([14, 23, 17, 26], fill=(20, 20, 24))
def el_silbon(d):
    d.rectangle([0, 0, 31, 27], fill=(205, 200, 180)); d.rectangle([0, 0, 31, 6], fill=(200, 170, 90)); d.rectangle([0, 6, 31, 8], fill=(90, 60, 30))
    d.ellipse([7, 11, 13, 18], fill=(10, 10, 10)); d.ellipse([18, 11, 24, 18], fill=(10, 10, 10)); d.rectangle([15, 19, 16, 22], fill=(120, 110, 90)); d.rectangle([9, 24, 22, 25], fill=(20, 20, 20)); teeth(d, 24, 9, 22, (245, 245, 235))
def krampus(d):
    d.rectangle([0, 0, 31, 27], fill=(55, 38, 28)); d.rectangle([5, 10, 12, 13], fill=(20, 12, 8)); d.rectangle([19, 10, 26, 13], fill=(20, 12, 8)); eyes(d, 12, 7, 20, 3, (255, 60, 20))
    d.rectangle([12, 18, 19, 20], fill=(25, 15, 10)); d.rectangle([13, 22, 18, 27], fill=(190, 30, 50)); teeth(d, 21, 9, 23)
def kitsune(d):
    d.rectangle([0, 0, 31, 27], fill=(240, 236, 228)); d.line([2, 6, 12, 12], fill=(210, 40, 30), width=2); d.line([29, 6, 19, 12], fill=(210, 40, 30), width=2)
    d.line([10, 4, 10, 20], fill=(210, 40, 30), width=1); d.line([21, 4, 21, 20], fill=(210, 40, 30), width=1); d.rectangle([7, 13, 13, 15], fill=(40, 200, 220)); d.rectangle([18, 13, 24, 15], fill=(40, 200, 220)); d.polygon([(14, 19), (17, 19), (15.5, 21)], fill=(30, 30, 30)); d.line([11, 23, 21, 23], fill=(200, 40, 40), width=1)
def wendigo(d):
    d.rectangle([0, 0, 31, 27], fill=(90, 82, 74)); d.ellipse([6, 9, 14, 18], fill=(5, 5, 5)); d.ellipse([17, 9, 25, 18], fill=(5, 5, 5)); d.rectangle([9, 12, 10, 13], fill=(255, 40, 20)); d.rectangle([20, 12, 21, 13], fill=(255, 40, 20))
    d.rectangle([14, 18, 17, 21], fill=(30, 28, 26)); d.rectangle([8, 23, 23, 27], fill=(15, 8, 8)); teeth(d, 23, 9, 23, (215, 210, 190)); d.line([4, 3, 8, 8], fill=(60, 55, 50), width=1)
def banshee(d):
    d.rectangle([0, 0, 31, 27], fill=(200, 215, 235)); d.rectangle([0, 0, 4, 27], fill=(150, 165, 190)); d.rectangle([27, 0, 31, 27], fill=(150, 165, 190)); d.rectangle([0, 0, 31, 4], fill=(150, 165, 190))
    d.ellipse([7, 10, 12, 16], fill=(20, 30, 60)); d.ellipse([19, 10, 24, 16], fill=(20, 30, 60)); d.ellipse([12, 18, 19, 27], fill=(10, 10, 25)); d.line([9, 17, 9, 26], fill=(120, 160, 220), width=1); d.line([22, 17, 22, 26], fill=(120, 160, 220), width=1)
def kuchisake(d):
    d.rectangle([0, 0, 31, 27], fill=(238, 228, 224)); d.rectangle([0, 0, 31, 6], fill=(14, 12, 14)); d.rectangle([0, 0, 5, 27], fill=(14, 12, 14)); d.rectangle([26, 0, 31, 27], fill=(14, 12, 14))
    d.rectangle([8, 11, 13, 12], fill=(10, 10, 10)); d.rectangle([18, 11, 23, 12], fill=(10, 10, 10)); d.ellipse([9, 13, 12, 16], fill=(10, 10, 10)); d.ellipse([19, 13, 22, 16], fill=(10, 10, 10))
    d.line([5, 17, 26, 22], fill=(150, 10, 20), width=2); d.line([5, 22, 26, 17], fill=(150, 10, 20), width=2); d.rectangle([9, 19, 22, 21], fill=(150, 10, 20)); teeth(d, 19, 10, 22, (240, 240, 240))
def doppelganger(d):
    d.rectangle([0, 0, 31, 27], fill=(150, 150, 154)); d.rectangle([8, 11, 12, 13], fill=(100, 100, 106)); d.rectangle([19, 11, 23, 13], fill=(100, 100, 106)); d.rectangle([14, 16, 17, 19], fill=(130, 130, 136))
    d.line([9, 23, 22, 23], fill=(60, 60, 64), width=1)
    for x in range(10, 22, 3): d.line([x, 21, x, 25], fill=(60, 60, 64), width=1)
    d.line([3, 3, 28, 24], fill=(170, 170, 176), width=1)
def hollow(d):
    d.rectangle([0, 0, 31, 27], fill=(8, 8, 10)); d.rectangle([9, 6, 11, 17], fill=(235, 235, 245)); d.rectangle([20, 6, 22, 17], fill=(235, 235, 245))
    d.line([6, 24, 25, 24], fill=(30, 30, 38), width=1); d.line([2, 0, 2, 27], fill=(24, 24, 30), width=1); d.line([29, 0, 29, 27], fill=(24, 24, 30), width=1)

ROLES = {
    "sasquatch": ((95, 65, 40), sasquatch), "mothman": ((55, 55, 62), mothman), "el_silbon": ((200, 195, 175), el_silbon),
    "krampus": ((70, 48, 34), krampus), "kitsune": ((236, 232, 224), kitsune), "wendigo": ((88, 80, 72), wendigo),
    "banshee": ((205, 218, 236), banshee), "kuchisake_onna": ((236, 226, 222), kuchisake), "doppelganger": ((148, 148, 152), doppelganger),
    "hollow_warden": ((10, 10, 12), hollow),
}

# ------------------------------------------------------------------ models (head cube + role-specific extras, all UV'd into the same 32x32 sheet)
FACE = [0, 0, 16, 14]; STRIP = [0, 14, 16, 16]
def cube(f, t, front=True):
    faces = {s: {"uv": STRIP, "texture": "#0"} for s in ("east", "west", "up", "down", "south")}
    faces["north"] = {"uv": FACE if front else STRIP, "texture": "#0"}
    return {"from": f, "to": t, "faces": faces}

EXTRAS = {
    "sasquatch": [([2, 8, 4], [14, 11, 12])],                                       # heavy brow / hair mass
    "mothman": [([5, 10, 7], [6, 18, 8]), ([10, 10, 7], [11, 18, 8])],              # antennae
    "el_silbon": [([-1, 10, 1], [17, 11, 15]), ([4, 11, 5], [12, 15, 11])],         # straw hat brim + crown
    "krampus": [([1, 9, 6], [3, 15, 8]), ([13, 9, 6], [15, 15, 8]), ([0, 14, 6], [2, 17, 8]), ([14, 14, 6], [16, 17, 8])],  # horns
    "kitsune": [([3, 10, 6], [6, 15, 8]), ([10, 10, 6], [13, 15, 8])],              # ears
    "wendigo": [([2, 10, 6], [4, 18, 8]), ([12, 10, 6], [14, 18, 8]), ([0, 16, 6], [2, 20, 8]), ([14, 16, 6], [16, 20, 8])],  # antlers
    "banshee": [([2, -6, 8], [14, 0, 11])],                                         # trailing hair
    "kuchisake_onna": [([2, -4, 8], [14, 0, 11])],
    "doppelganger": [],
    "hollow_warden": [([6, 10, 6], [10, 20, 10])],                                  # tall hood point
}

def model(role):
    els = [cube([3, 0, 4], [13, 10, 12])]
    for f, t in EXTRAS[role]: els.append(cube(f, t, front=False))
    return {
        "textures": {"0": f"nightmare_night:item/mask_{role}", "particle": f"nightmare_night:item/mask_{role}"},
        "elements": els,
        "display": {   # tweak these in Blockbench if the mask sits wrong on the head
            "head":  {"rotation": [0, 180, 0], "translation": [0, -6, 0], "scale": [1.3, 1.3, 1.3]},
            "gui":   {"rotation": [20, 205, 0], "translation": [0, -1, 0], "scale": [0.85, 0.85, 0.85]},
            "fixed": {"rotation": [0, 180, 0], "scale": [0.9, 0.9, 0.9]},
            "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 3, 1], "scale": [0.6, 0.6, 0.6]},
            "firstperson_righthand": {"rotation": [0, 160, 0], "scale": [0.6, 0.6, 0.6]},
        },
    }

# ------------------------------------------------------------------ sounds (ffmpeg synth)
def ff(name, src, post="", dur=2.0, vol=1.0):
    out = os.path.join(NS, "sounds", f"{name}.ogg")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    chain = (post + "," if post else "") + f"afade=t=in:d=0.02,afade=t=out:st={max(0.0, dur - 0.15):.2f}:d=0.15,volume={vol}"
    cmd = ["ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", src, "-af", chain, "-ac", "1", "-ar", "44100", "-c:a", "libvorbis", "-q:a", "4", out]
    subprocess.run(cmd, check=True)

def synth():
    S = 44100
    ev = {}
    def add(event, name, src, post="", dur=2.0, vol=1.0):
        ff(name, f"{src}:s={S}:d={dur}" if src.startswith("aevalsrc") else src.replace("D", str(dur)), post, dur, vol)
        ev[event] = name
    add("ambient.whisper", "ambient_whisper", "anoisesrc=d=D:c=pink:r=44100:a=0.6", "bandpass=f=2800:w=2200,tremolo=f=9:d=0.95,lowpass=f=6000", 3.0, 120)
    add("ambient.heartbeat", "ambient_heartbeat", "aevalsrc='0.9*sin(2*PI*55*t)*exp(-16*t)+0.7*sin(2*PI*48*(t-0.22))*exp(-16*(t-0.22))*gte(t,0.22)'", "", 0.8, 1.6)
    add("event.start", "event_start", "aevalsrc='0.35*sin(2*PI*55*t)+0.25*sin(2*PI*82.4*t)*(1+0.3*sin(2*PI*0.7*t))+0.2*sin(2*PI*329.6*t)*exp(-1.1*t)+0.15*sin(2*PI*349.2*t)*exp(-1.1*t)'", "aecho=0.8:0.7:600:0.4", 5.0, 1.2)
    add("wheel.tick", "wheel_tick", "aevalsrc='0.8*sin(2*PI*1400*t)*exp(-90*t)'", "", 0.12, 4.0)
    add("wheel.spin", "wheel_spin", "anoisesrc=d=D:c=white:r=44100:a=0.4", "lowpass=f=900,tremolo=f=12:d=0.8", 1.5, 5.0)
    add("wheel.reveal", "wheel_reveal", "aevalsrc='0.9*sin(2*PI*50*t)*exp(-3*t)+0.5*sin(2*PI*100*t)*exp(-5*t)+0.2*sin(2*PI*660*t)*exp(-4*t)'", "aecho=0.8:0.6:300:0.5", 2.0, 1.4)
    add("ability.roar", "ability_roar", "aevalsrc='0.6*sin(2*PI*(75+25*sin(2*PI*8*t))*t)+0.3*sin(2*PI*(150+40*sin(2*PI*11*t))*t)'", "lowpass=f=900,acrusher=bits=6:mix=0.3", 1.4, 1.5)
    add("ability.omen", "ability_omen", "aevalsrc='0.35*sin(2*PI*880*t)+0.3*sin(2*PI*1320*t)*(1+sin(2*PI*5*t))+0.2*sin(2*PI*1760*t)'", "tremolo=f=6:d=0.5,aecho=0.8:0.7:200:0.5", 1.6, 0.9)
    add("ability.whistle", "ability_whistle", "aevalsrc='0.6*sin(2*PI*(1700-300*t+90*sin(2*PI*5*t))*t)'", "aecho=0.8:0.6:250:0.4", 1.8, 1.2)
    add("ability.chain", "ability_chain", "aevalsrc='0.7*sin(2*PI*2300*t)*exp(-30*mod(t,0.12))+0.4*sin(2*PI*3100*t)*exp(-45*mod(t,0.12))'", "", 0.9, 0.9)
    add("ability.foxfire", "ability_foxfire", "aevalsrc='0.4*sin(2*PI*(500+400*t)*t)+0.2*sin(2*PI*(1000+800*t)*t)'", "tremolo=f=14:d=0.6,aecho=0.8:0.7:150:0.5", 1.4, 1.0)
    add("ability.howl", "ability_howl", "aevalsrc='0.6*sin(2*PI*(230+110*sin(PI*t/2.6)+6*sin(2*PI*6*t))*t)+0.2*sin(2*PI*(460+220*sin(PI*t/2.6))*t)'", "aecho=0.8:0.7:450:0.4,lowpass=f=2500", 2.8, 1.3)
    add("ability.wail", "ability_wail", "aevalsrc='0.5*sin(2*PI*(900+500*t+40*sin(2*PI*8*t))*t)+0.3*sin(2*PI*(1800+900*t)*t)'", "aecho=0.8:0.7:300:0.5", 2.0, 1.2)
    add("ability.whisper_pretty", "ability_whisper_pretty", "anoisesrc=d=D:c=pink:r=44100:a=0.7", "bandpass=f=3200:w=1800,tremolo=f=7:d=0.9", 1.2, 120)
    add("ability.swap", "ability_swap", "aevalsrc='0.5*sin(2*PI*(1200-1000*t)*t)'", "aecho=0.8:0.6:120:0.4", 0.7, 1.0)
    add("ability.lightsout", "ability_lightsout", "aevalsrc='0.7*sin(2*PI*(160-55*t)*t)+0.3*sin(2*PI*(80-25*t)*t)'", "aecho=0.8:0.8:500:0.4", 2.4, 1.4)
    return ev

def main():
    os.makedirs(os.path.join(NS, "textures", "item"), exist_ok=True)
    for r, (skin, fn) in ROLES.items(): mask(r, skin, fn)
    for r in ROLES: w(os.path.join(NS, "models", "item", f"mask_{r}.json"), model(r))

    # vanilla paper item -> our masks when custom_model_data string is "mask_<role>"
    w(os.path.join(ROOT, "assets", "minecraft", "items", "paper.json"), {"model": {
        "type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
        "cases": [{"when": f"mask_{r}", "model": {"type": "minecraft:model", "model": f"nightmare_night:item/mask_{r}"}} for r in ROLES],
        "fallback": {"type": "minecraft:model", "model": "minecraft:item/paper"}}})

    ev = synth()
    w(os.path.join(NS, "sounds.json"), {e: {"sounds": [f"nightmare_night:{n}"], "subtitle": f"nightmare_night.subtitle.{e}"} for e, n in ev.items()})
    w(os.path.join(NS, "lang", "en_us.json"), {f"nightmare_night.subtitle.{e}": e.replace(".", ": ").replace("_", " ").title() for e in ev})
    w(os.path.join(ROOT, "pack.mcmeta"), {"pack": {"description": "Nightmare Night - masks and sounds", "min_format": [75, 0], "max_format": [75, 0]}})
    print("generated", len(ROLES), "masks,", len(ev), "sounds")

if __name__ == "__main__":
    main()
