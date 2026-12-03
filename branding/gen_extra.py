# Cometgram: açılış (splash) ikonu, QR merkez logoları (SVG + Lottie), Hizmet Şartları logosu
import json, math, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from generate_icons import *   # noqa  (star, T, TAILS, STARS, GCX, GCY, render, svg, full_icon, C1, C2, OUT, R)

def circle_path(cx, cy, r):
    k = 0.5523 * r
    return (f"M {cx} {cy-r} C {cx+k:.3f} {cy-r} {cx+r} {cy-k:.3f} {cx+r} {cy} C {cx+r} {cy+k:.3f} {cx+k:.3f} {cy+r} {cx} {cy+r} "
            f"C {cx-k:.3f} {cy+r} {cx-r} {cy+k:.3f} {cx-r} {cy} C {cx-r} {cy-k:.3f} {cx-k:.3f} {cy-r} {cx} {cy-r} Z")

# 1) Android 12+ açılış ikonu (animated-vector), Telegram'ınkiyle aynı yapı: daire büyür, işaret ölçeklenir
def splash():
    s, cx, cy = 1.56, 160, 160
    paths = []
    for i, (p0, p1, w, op) in enumerate(TAILS):
        a = T(*p0, s, cx, cy); b = T(*p1, s, cx, cy)
        paths.append(f'''                    <path android:pathData="M {a[0]:.2f} {a[1]:.2f} L {b[0]:.2f} {b[1]:.2f}" android:strokeColor="#FFFFFF" android:strokeAlpha="{op}" android:strokeWidth="{w*s:.2f}" android:strokeLineCap="round"/>''')
    for (c, r, op) in STARS:
        p = T(*c, s, cx, cy)
        paths.append(f'''                    <path android:pathData="{star(p[0], p[1], r*s)}" android:fillColor="#FFFFFF" android:fillAlpha="{op}"/>''')
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- wizardsoft: Cometgram açılış ikonu (Android 12+) -->
<animated-vector
    xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt">
    <aapt:attr name="android:drawable">
        <vector
            android:name="splash"
            android:width="320dp"
            android:height="320dp"
            android:viewportWidth="320"
            android:viewportHeight="320">
            <group android:name="bg">
                <path
                    android:name="circle"
                    android:pathData="{circle_path(160,160,50)}"
                    android:fillAlpha="0">
                    <aapt:attr name="android:fillColor">
                        <gradient android:type="linear" android:startX="60" android:startY="60" android:endX="260" android:endY="260"
                            android:startColor="{C1}" android:endColor="{C2}"/>
                    </aapt:attr>
                </path>
            </group>
            <group
                android:name="fg"
                android:pivotX="160"
                android:pivotY="160"
                android:scaleX="0"
                android:scaleY="0">
{chr(10).join(paths)}
            </group>
        </vector>
    </aapt:attr>
    <target android:name="circle">
        <aapt:attr name="android:animation">
            <set>
                <objectAnimator android:propertyName="pathData" android:startOffset="100" android:duration="300"
                    android:valueFrom="{circle_path(160,160,50)}"
                    android:valueTo="{circle_path(160,160,100)}"
                    android:valueType="pathType" android:interpolator="@android:anim/overshoot_interpolator"/>
                <objectAnimator android:propertyName="fillAlpha" android:startOffset="100" android:duration="100"
                    android:valueFrom="0" android:valueTo="1" android:valueType="floatType"
                    android:interpolator="@android:interpolator/fast_out_slow_in"/>
            </set>
        </aapt:attr>
    </target>
    <target android:name="fg">
        <aapt:attr name="android:animation">
            <set>
                <objectAnimator android:propertyName="scaleX" android:startOffset="150" android:duration="300"
                    android:valueFrom="0" android:valueTo="1" android:valueType="floatType" android:interpolator="@android:anim/overshoot_interpolator"/>
                <objectAnimator android:propertyName="scaleY" android:startOffset="150" android:duration="300"
                    android:valueFrom="0" android:valueTo="1" android:valueType="floatType" android:interpolator="@android:anim/overshoot_interpolator"/>
            </set>
        </aapt:attr>
    </target>
</animated-vector>
'''

# 2) QR kodun ortasındaki logo (SVG, 150x150, Telegram'ınki gibi daire zeminli)
def qr_svg():
    W = 150
    body = (f'<defs><linearGradient id="bg" x1="0" y1="0" x2="{W}" y2="{W}" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="{C1}"/><stop offset="1" stop-color="{C2}"/></linearGradient></defs>'
            f'<circle cx="75" cy="75" r="75" fill="url(#bg)"/>' + glyph_svg(1.12, 75, 75, fade=False))
    return '<?xml version="1.0" encoding="UTF-8"?>' + svg(W, W, body)

# 3) Lottie: QR ekranları ve yuvarlak video filigranı için beyaz kuyruklu yıldız (Telegram'ın "Plane" animasyonu yerine)
def lottie():
    s, cx, cy = 512 * 0.80 / 77, 256, 256
    def static(v): return {"a": 0, "k": v}
    def tr(): return {"ty": "tr", "p": static([0, 0]), "a": static([0, 0]), "s": static([100, 100]), "r": static(0), "o": static(100), "sk": static(0), "sa": static(0), "nm": "Transform"}
    def ease(t, s0, s1): return {"t": t, "s": s0, "e": s1, "i": {"x": [0.2], "y": [1]}, "o": {"x": [0.4], "y": [0]}}
    groups = []
    for n, (p0, p1, w, op) in enumerate(TAILS):
        a = T(*p0, s, cx, cy); b = T(*p1, s, cx, cy)
        groups.append({"ty": "gr", "nm": f"Tail {n+1}", "it": [
            {"ty": "sh", "ks": static({"i": [[0, 0], [0, 0]], "o": [[0, 0], [0, 0]], "v": [[round(a[0], 2), round(a[1], 2)], [round(b[0], 2), round(b[1], 2)]], "c": False})},
            {"ty": "tm", "s": static(0), "o": static(0), "m": 1,
             "e": {"a": 1, "k": [ease(20 + 3 * n, [0], [100]), {"t": 34 + 3 * n, "s": [100]}]}},
            {"ty": "st", "c": static([1, 1, 1, 1]), "o": static(round(op * 100)), "w": static(round(w * s, 2)), "lc": 2, "lj": 2},
            tr()]})
    for n, (c, r, op) in enumerate(STARS):
        p = T(*c, s, cx, cy); rr = r * s; k1, k2 = 0.12, 0.30
        v = [[0, -rr], [rr, 0], [0, rr], [-rr, 0]]
        o = [[rr*k1, rr*(1-k2)], [-rr*(1-k2), rr*k1], [-rr*k1, -rr*(1-k2)], [rr*(1-k2), -rr*k1]]
        i = [[-rr*k1, rr*(1-k2)], [-rr*(1-k2), -rr*k1], [rr*k1, -rr*(1-k2)], [rr*(1-k2), rr*k1]]
        rnd = lambda L: [[round(x, 2), round(y, 2)] for x, y in L]
        t = tr(); t["p"] = static([round(p[0], 2), round(p[1], 2)])
        t["s"] = {"a": 1, "k": [ease(20 + 4 * n, [0, 0], [100, 100]), ease(34 + 4 * n, [100, 100], [92, 92]), ease(52 + 4 * n, [92, 92], [100, 100]), {"t": 70, "s": [100, 100]}]}
        groups.append({"ty": "gr", "nm": f"Star {n+1}", "it": [
            {"ty": "sh", "ks": static({"i": rnd(i), "o": rnd(o), "v": rnd(v), "c": True})},
            {"ty": "fl", "c": static([1, 1, 1, 1]), "o": static(round(op * 100)), "r": 1},
            t]})
    layer = {"ddd": 0, "ind": 1, "ty": 4, "nm": "Comet", "sr": 1,
             "ks": {"o": static(100), "r": static(0), "p": static([256, 256, 0]), "a": static([256, 256, 0]), "s": static([100, 100, 100])},
             "ao": 0, "shapes": groups, "ip": 0, "op": 120, "st": 0, "bm": 0}
    return {"tgs": 1, "v": "5.5.2", "fr": 60, "ip": 20, "op": 74, "w": 512, "h": 512, "nm": "cometgram", "ddd": 0, "assets": [], "layers": [layer]}

if __name__ == "__main__":
    os.makedirs(f"{OUT}/{R}/drawable", exist_ok=True); os.makedirs(f"{OUT}/{R}/raw", exist_ok=True)
    open(f"{OUT}/{R}/drawable/tg_splash_320.xml", "w").write(splash())
    open(f"{OUT}/{R}/raw/qr_logo.svg", "w").write(qr_svg())
    L = json.dumps(lottie(), separators=(",", ":"))
    for n in ["plane_logo_plain.json", "qr_code_logo.json"]:
        open(f"{OUT}/{R}/raw/{n}", "w").write(L)
    # Hizmet Şartları ekranındaki logo (logo_middle): mdpi 68 px
    for d, m, ext in [("mdpi", 1, "webp"), ("hdpi", 1.5, "webp"), ("xhdpi", 2, "png"), ("xxhdpi", 3, "png")]:
        n = int(68 * m)
        render(full_icon(circle=True, scale=0.78), n, n, f"{OUT}/{R}/drawable-{d}/logo_middle.{ext}")
    print("ok")
