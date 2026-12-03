import subprocess, os, io
from PIL import Image
C1, C2 = "#2563EB", "#4338CA"
OUT = "/home/claude/brand/out"; os.makedirs(OUT, exist_ok=True)

def star(cx, cy, r):
    k1, k2 = 0.12, 0.30
    p = lambda x, y: f"{x:.2f} {y:.2f}"
    return (f"M{p(cx,cy-r)} C{p(cx+r*k1,cy-r*k2)} {p(cx+r*k2,cy-r*k1)} {p(cx+r,cy)} "
            f"C{p(cx+r*k2,cy+r*k1)} {p(cx+r*k1,cy+r*k2)} {p(cx,cy+r)} "
            f"C{p(cx-r*k1,cy+r*k2)} {p(cx-r*k2,cy+r*k1)} {p(cx-r,cy)} "
            f"C{p(cx-r*k2,cy-r*k1)} {p(cx-r*k1,cy-r*k2)} {p(cx,cy-r)} Z")

# glyph in 108-unit design space; bbox approx x 17.5..94, y 20..88.5
GCX, GCY = 55.75, 54.25
TAILS = [((60,46),(22,84),9,1.0), ((71,55),(45,81),5,0.7), ((52,38),(33,57),4,0.55)]
STARS = [((70,37),17,1.0), ((89,62),5,0.85)]

def T(x, y, s, cx, cy):  # map design point -> target, scale s around glyph center to (cx,cy)
    return cx + (x-GCX)*s, cy + (y-GCY)*s

def glyph_svg(s, cx, cy, fade=True, tails=TAILS, color="#ffffff", gid="g", stars=None):
    stars = stars or STARS
    out = []
    if fade:
        a = T(66,40,s,cx,cy); b = T(22,84,s,cx,cy)
        out.append(f'<defs><linearGradient id="{gid}" gradientUnits="userSpaceOnUse" x1="{a[0]:.2f}" y1="{a[1]:.2f}" x2="{b[0]:.2f}" y2="{b[1]:.2f}"><stop offset="0" stop-color="{color}"/><stop offset="1" stop-color="{color}" stop-opacity="0"/></linearGradient></defs>')
    for (p0,p1,w,op) in tails:
        a = T(*p0,s,cx,cy); b = T(*p1,s,cx,cy)
        paint = f"url(#{gid})" if fade else color
        out.append(f'<path d="M{a[0]:.2f} {a[1]:.2f} L{b[0]:.2f} {b[1]:.2f}" stroke="{paint}" stroke-width="{w*s:.2f}" stroke-linecap="round" fill="none" opacity="{op if fade else 1}"/>')
    for (c,r,op) in stars:
        p = T(*c,s,cx,cy)
        out.append(f'<path d="{star(p[0],p[1],r*s)}" fill="{color}" opacity="{op if fade else 1}"/>')
    return "".join(out)

def bg_defs(W):
    return f'<defs><linearGradient id="bg" x1="0" y1="0" x2="{W}" y2="{W}" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="{C1}"/><stop offset="1" stop-color="{C2}"/></linearGradient></defs>'

def svg(W, H, body): return f'<svg xmlns="http://www.w3.org/2000/svg" width="{W}" height="{H}" viewBox="0 0 {W} {H}">{body}</svg>'

def render(svgtxt, w, h, path):
    png = subprocess.run(["rsvg-convert","-w",str(w),"-h",str(h)], input=svgtxt.encode(), capture_output=True, check=True).stdout
    im = Image.open(io.BytesIO(png)).convert("RGBA")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    if path.endswith(".webp"): im.save(path, "WEBP", lossless=True)
    else: im.save(path, optimize=True)
    return im

D = {"mdpi":1,"hdpi":1.5,"xhdpi":2,"xxhdpi":3,"xxxhdpi":4}
R = "res"  # relative to TMessagesProj/src/main

# 1) master full icon (squircle) — used for store + legacy
def full_icon(W=108, inset=0, rx_ratio=0.24, circle=False, scale=0.86):
    side = W - 2*inset
    shape = (f'<circle cx="{W/2}" cy="{W/2}" r="{side/2}" fill="url(#bg)"/>' if circle
             else f'<rect x="{inset}" y="{inset}" width="{side}" height="{side}" rx="{side*rx_ratio}" fill="url(#bg)"/>')
    return svg(W, W, bg_defs(W) + shape + glyph_svg(scale*side/108, W/2, W/2))

open(f"{OUT}/cometgram_icon_master.svg","w").write(full_icon())
render(full_icon(inset=0, rx_ratio=0), 512, 512, f"{OUT}/store/play_icon_512.png")   # Play: full-bleed square, Play masks it
render(full_icon(), 1024, 1024, f"{OUT}/store/cometgram_icon_1024_rounded.png")

for d, m in D.items():
    n = int(48*m)
    render(full_icon(inset=4, rx_ratio=0.24), n, n, f"{OUT}/{R}/mipmap-{d}/ic_launcher.png")
    render(full_icon(inset=4, circle=True, scale=0.78), n, n, f"{OUT}/{R}/mipmap-{d}/ic_launcher_round.png")
    # adaptive foreground (108dp canvas, safe zone 66dp)
    f = int(108*m)
    fg = svg(108,108, glyph_svg(0.66, 54, 54))
    for name in ["icon_foreground","icon_foreground_round","icon_foreground_sa"]:
        render(fg, f, f, f"{OUT}/{R}/mipmap-{d}/{name}.png")

# 2) notification (alpha silhouette, 24dp, 2dp padding)
NT = [TAILS[0], TAILS[1]]
for d, m in D.items():
    if d == "xxxhdpi": continue
    n = int(24*m)
    s = svg(24,24, glyph_svg(20/72, 13.1, 12.1, fade=False, tails=NT, stars=[STARS[0]]))
    render(s, n, n, f"{OUT}/{R}/drawable-{d}/notification.webp")

# 3) intro texture replacing intro_tg_plane (same pixel sizes)
sizes = {"mdpi":(82,74),"hdpi":(123,111),"xhdpi":(164,148),"xxhdpi":(246,222)}
for d,(w,h) in sizes.items():
    s = svg(82,74, glyph_svg(74/72, 41, 37, gid="i"))
    render(s, w, h, f"{OUT}/{R}/drawable-{d}/intro_tg_plane.webp")

# 4) monochrome vector drawable (themed icons, Android 13+), safe zone scale
def vec_mono():
    s, cx, cy = 0.66, 54, 54
    parts = []
    for (p0,p1,w,op) in TAILS:
        a = T(*p0,s,cx,cy); b = T(*p1,s,cx,cy)
        parts.append(f'    <path android:pathData="M{a[0]:.2f},{a[1]:.2f} L{b[0]:.2f},{b[1]:.2f}" android:strokeColor="#FFFFFFFF" android:strokeWidth="{w*s:.2f}" android:strokeLineCap="round" android:strokeAlpha="{op}"/>')
    for (c,r,op) in STARS:
        p = T(*c,s,cx,cy)
        parts.append(f'    <path android:pathData="{star(p[0],p[1],r*s)}" android:fillColor="#FFFFFFFF"/>')
    return ('<?xml version="1.0" encoding="utf-8"?>\n<!-- wizardsoft: Cometgram monochrome launcher glyph -->\n'
            '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">\n'
            + "\n".join(parts) + "\n</vector>\n")
os.makedirs(f"{OUT}/{R}/drawable", exist_ok=True)
open(f"{OUT}/{R}/drawable/cometgram_mono.xml","w").write(vec_mono())

# 5) background drawables
grad = lambda: ('<?xml version="1.0" encoding="utf-8"?>\n<!-- wizardsoft: Cometgram icon background -->\n<shape xmlns:android="http://schemas.android.com/apk/res/android">\n'
                f'    <gradient android:type="linear" android:angle="315" android:startColor="{C1}" android:endColor="{C2}" />\n</shape>\n')
for n in ["icon_background_sa.xml"]:
    open(f"{OUT}/{R}/drawable/{n}","w").write(grad())
for n in ["icon_background.xml","icon_background_round.xml"]:
    open(f"{OUT}/{R}/drawable/{n}","w").write('<?xml version="1.0" encoding="utf-8"?>\n<!-- wizardsoft: Cometgram, no Telegram shine overlay -->\n<layer-list xmlns:android="http://schemas.android.com/apk/res/android">\n    <item android:drawable="@drawable/icon_background_sa" />\n</layer-list>\n')
os.makedirs(f"{OUT}/{R}/mipmap-anydpi-v26", exist_ok=True)
for n, fg, bgd in [("ic_launcher.xml","icon_foreground","icon_background"),("ic_launcher_round.xml","icon_foreground_round","icon_background_round")]:
    open(f"{OUT}/{R}/mipmap-anydpi-v26/{n}","w").write(f'<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n    <background android:drawable="@drawable/{bgd}" />\n    <foreground android:drawable="@mipmap/{fg}" />\n    <monochrome android:drawable="@drawable/cometgram_mono" />\n</adaptive-icon>\n')
print("ok")
