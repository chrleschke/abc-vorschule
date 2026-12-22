#!/usr/bin/env python3
"""Laternen-Motiv: eine Quelle für Launcher-Icon, Startbild und Store-Grafiken.

    python3 tools/icon/make_icon.py            # schreibt alles neu
    python3 tools/icon/make_icon.py --no-png   # ohne Chrome, nur XML/SVG/HTML

Schreibt res/drawable/ic_launcher_{background,foreground,monochrome}.xml,
res/drawable/splash_lantern.xml, docs/release/store/{icon.svg,feature-graphic.html}
und daraus (Chrome headless) die beiden PNGs samt Kopie unter app/src/main/play/.
Nur Standardbibliothek. Farben: Dusk*/Hill*/Tree* aus ui/theme/Color.kt, die
Laterne nah an Lantern* aus PathBackground.kt.
"""
import math, random, shutil, struct, subprocess, sys, tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"
STORE = ROOT / "docs/release/store"
PLAY = ROOT / "app/src/main/play/listings/de-DE/graphics"
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
INK = "#3A1F18"
RIM = "#7A3B2A"


# ---------- Buchstabe als Pfad (VectorDrawable kennt keinen Text) ----------

def glyph(char, size, cx, baseline):
    """Umriss aus Silbo Fibel Bold (glyf-Tabelle, einfache Glyphe), mittig auf cx."""
    b = (RES / "font/silbo_fibel_bold.ttf").read_bytes()
    u16 = lambda o: struct.unpack(">H", b[o:o + 2])[0]
    i16 = lambda o: struct.unpack(">h", b[o:o + 2])[0]
    u32 = lambda o: struct.unpack(">I", b[o:o + 4])[0]
    tab = {b[12 + 16 * i:16 + 16 * i].decode(): u32(20 + 16 * i) for i in range(u16(4))}
    em, long_loca = u16(tab["head"] + 18), i16(tab["head"] + 50)
    gid, code = 0, ord(char)
    for i in range(u16(tab["cmap"] + 2)):
        t = tab["cmap"] + u32(tab["cmap"] + 8 + 8 * i)
        if u16(t) != 4:
            continue
        n = u16(t + 6)
        for s in range(0, n, 2):
            end, start = u16(t + 14 + s), u16(t + 16 + n + s)
            if start <= code <= end:
                ro = t + 16 + 3 * n + s
                r = u16(ro)
                g = u16(ro + r + 2 * (code - start)) if r else code
                gid = (g + u16(t + 16 + 2 * n + s)) & 0xFFFF
                break
        if gid:
            break
    loca = tab["loca"]
    p = tab["glyf"] + (u32(loca + 4 * gid) if long_loca else 2 * u16(loca + 2 * gid))
    contours = i16(p)
    assert gid and contours > 0, f"{char}: keine einfache Glyphe"
    p += 10
    ends = [u16(p + 2 * i) for i in range(contours)]
    p += 2 * contours
    p += 2 + u16(p)
    count, flags = ends[-1] + 1, []
    while len(flags) < count:
        f = b[p]; p += 1
        flags.append(f)
        if f & 8:
            flags += [f] * b[p]; p += 1

    def axis(short, same):
        nonlocal p
        v, out = 0, []
        for f in flags:
            if f & short:
                v += b[p] if f & same else -b[p]; p += 1
            elif not f & same:
                v += i16(p); p += 2
            out.append(v)
        return out
    xs, ys = axis(2, 16), axis(4, 32)
    k = size / em
    ox = cx - (min(xs) + max(xs)) / 2 * k
    pt = lambda q: f"{ox + q[0] * k:.2f},{baseline - q[1] * k:.2f}"
    d, first = "", 0
    for e in ends:
        c = [(xs[i], ys[i], flags[i] & 1) for i in range(first, e + 1)]
        first = e + 1
        full = []
        for i, q in enumerate(c):
            prev = c[i - 1]
            if not q[2] and not prev[2]:
                full.append(((q[0] + prev[0]) / 2, (q[1] + prev[1]) / 2, 1))
            full.append(q)
        while not full[0][2]:
            full.append(full.pop(0))
        d += "M" + pt(full[0])
        i = 1
        while i < len(full):
            if full[i][2]:
                d += "L" + pt(full[i]); i += 1
            else:
                d += "Q" + pt(full[i]) + " " + pt(full[(i + 1) % len(full)]); i += 2
        d += "Z"
    return d


# ---------- Formen: (Pfad, Füllung, Attribute); Füllung = Hex oder Verlauf ----------

def circle(x, y, r):
    return f"M{x - r:.2f},{y:.2f} a{r:.2f},{r:.2f} 0 1 0 {2 * r:.2f},0 a{r:.2f},{r:.2f} 0 1 0 {-2 * r:.2f},0 Z"

def glow(x, y, r, a=0.6):
    return (circle(x, y, r), ("radial", x, y, r, [(0, "#FFC878", a), (.45, "#FFC878", a * .42), (1, "#FFC878", 0)]), {})

BODY = ("M42,30 C50,27.6 58,27.6 66,30 C68.4,30.8 69.8,32 70.7,34.2 C73.9,42 75,50 74.2,57 "
        "C73.5,63.6 71.8,69.6 69.8,75 C60.5,78 47.5,78 38.2,75 C36.2,69.6 34.5,63.6 33.8,57 "
        "C33,50 34.1,42 37.3,34.2 C38.2,32 39.6,30.8 42,30 Z")
RING = "M38,75.4 C47.4,78.4 60.6,78.4 70,75.4"
RIBS = ["M47.6,28.8 C43.6,42 43.4,62 47.4,76.6", "M60.4,28.8 C64.4,42 64.6,62 60.6,76.6"]
LETTER = lambda: glyph("S", 33, 54, 64)

def lantern():
    """Die große Laterne im 108er-Raum, Mitte (54, 53), innerhalb der 66-dp-Safe-Zone."""
    return [
        (BODY, ("linear", 54, 28, 54, 78, [(0, "#CF6B43", 1), (.45, "#EC9A5C", 1), (1, "#FFDC95", 1)]), {}),
        (BODY, ("radial", 54, 72, 30, [(0, "#FFF3C4", .75), (1, "#FFF3C4", 0)]), {}),
        *[(r, None, dict(stroke="#A9502F", sw=.7, sa=.3)) for r in RIBS],
        (RING, None, dict(stroke=RIM, sw=2.4)),
        (LETTER(), INK, {}),
    ]

def small(x, y, w, rot=0, a=1.0):
    """Kleine Laterne wie im Himmel der App: Trapez mit Rand oben."""
    h = w * 1.33
    t = math.radians(rot)
    q = lambda px, py: f"{x + px * math.cos(t) - py * math.sin(t):.2f},{y + px * math.sin(t) + py * math.cos(t):.2f}"
    return [
        glow(x, y + h * .5, w * 1.6, .5 * a),
        (f"M{q(-w * .3, 0)} L{q(w * .3, 0)} L{q(w * .5, h * .78)} Q{q(0, h * 1.02)} {q(-w * .5, h * .78)} Z",
         ("linear", x, y, x, y + h, [(0, "#CF6B43", a), (.55, "#F0A567", a), (1, "#FFE3A0", a)]), {}),
        (f"M{q(-w * .32, -h * .05)} L{q(w * .32, -h * .05)} L{q(w * .32, h * .03)} L{q(-w * .32, h * .03)} Z", RIM, dict(fa=a)),
    ]

def stars(n, w, top, bottom, r, seed, avoid=None):
    rnd, out = random.Random(seed), []
    while len(out) < n:
        x, y = rnd.uniform(0, w), rnd.uniform(top, bottom)
        if avoid and math.hypot(x - avoid[0], y - avoid[1]) < avoid[2]:
            continue
        out.append((circle(x, y, rnd.uniform(.5, 1) * r), "#F8F9F8", dict(fa=round(rnd.uniform(.4, .85), 2))))
    return out

def landscape(w, h, horizon, k, trees):
    def hill(base, amp, phase, color, spots):
        y = lambda x: base - amp * k * math.sin(x / w * 3.4 + phase)
        out = []
        for t in spots:
            x, r = t * w, 3.4 * k
            out += [(f"M{x - .5 * k:.2f},{y(x) - r * 1.2:.2f} h{k:.2f} v{r * 1.8:.2f} h{-k:.2f} Z", "#0B1518", {}),
                    (circle(x, y(x) - r * 1.5, r), "#0E1B1F", {}),
                    (circle(x - r * .65, y(x) - r * 1.05, r * .72), "#0E1B1F", {})]
        pts = " ".join(f"L{w * i / 24:.2f},{y(w * i / 24):.2f}" for i in range(25))
        return out + [(f"M0,{h} {pts} L{w},{h} Z", color, {})]
    sky = ("linear", w / 2, 0, w / 2, horizon + 4 * k,
           [(0, "#1C1A42", 1), (.38, "#342A60", 1), (.7, "#7A4670", 1), (.91, "#D98A5C", 1), (1, "#F0B073", 1)])
    return ([(f"M0,0 H{w} V{h} H0 Z", sky, {})],
            hill(horizon, 2, .2, "#2B3F4F", trees[0]) + hill(horizon + 7 * k, 1.8, 1.6, "#1D3035", trees[1])
            + hill(horizon + 14 * k, 1.3, 2.9, "#132327", ()))


# ---------- Ausgabe ----------

def argb(c, a=1.0):
    return f"#{round(a * 255):02X}{c[1:]}"

def vd_path(d, fill, o, ind="    "):
    at = [f'android:pathData="{d}"']
    if isinstance(fill, str):
        at.insert(0, f'android:fillColor="{fill}"')
        if "fa" in o: at.append(f'android:fillAlpha="{o["fa"]}"')
    if o.get("rule"): at.append('android:fillType="evenOdd"')
    if "stroke" in o:
        at += [f'android:strokeColor="{o["stroke"]}"', f'android:strokeWidth="{o["sw"]}"', 'android:strokeLineCap="round"']
        if "sa" in o: at.append(f'android:strokeAlpha="{o["sa"]}"')
    head = f"{ind}<path\n" + "\n".join(f"{ind}    {a}" for a in at)
    if not isinstance(fill, tuple):
        return head + " />\n"
    kind, *g, stops = fill
    pos = (f'android:type="linear" android:startX="{g[0]:.2f}" android:startY="{g[1]:.2f}" android:endX="{g[2]:.2f}" android:endY="{g[3]:.2f}"'
           if kind == "linear" else
           f'android:type="radial" android:centerX="{g[0]:.2f}" android:centerY="{g[1]:.2f}" android:gradientRadius="{g[2]:.2f}"')
    items = "".join(f'{ind}            <item android:offset="{s}" android:color="{argb(c, a)}" />\n' for s, c, a in stops)
    return (f'{head}>\n{ind}    <aapt:attr name="android:fillColor">\n{ind}        <gradient {pos}>\n{items}'
            f'{ind}        </gradient>\n{ind}    </aapt:attr>\n{ind}</path>\n')

def vd(name, size, comment, layers):
    s = ('<?xml version="1.0" encoding="utf-8"?>\n'
         f'<!--\n    {comment}\n\n    Erzeugt von tools/icon/make_icon.py, nicht von Hand ändern.\n-->\n'
         '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    xmlns:aapt="http://schemas.android.com/aapt"\n'
         f'    android:width="{size}dp"\n    android:height="{size}dp"\n    android:viewportWidth="{size}"\n    android:viewportHeight="{size}">\n')
    for tf, shapes in layers:
        if tf:
            s += "    <group" + "".join(f'\n        android:{k}="{v}"' for k, v in tf.items()) + ">\n"
        s += "".join(vd_path(*x, ind="        " if tf else "    ") for x in shapes)
        if tf: s += "    </group>\n"
    (RES / "drawable" / name).write_text(s + "</vector>\n")

def svg_shapes(shapes, defs):
    s = ""
    for d, fill, o in shapes:
        if isinstance(fill, tuple):
            i = f"g{len(defs)}"
            kind, *g, stops = fill
            st = "".join(f'<stop offset="{a}" stop-color="{c}" stop-opacity="{round(al, 3)}"/>' for a, c, al in stops)
            defs.append(f'<linearGradient id="{i}" gradientUnits="userSpaceOnUse" x1="{g[0]}" y1="{g[1]}" x2="{g[2]}" y2="{g[3]}">{st}</linearGradient>'
                        if kind == "linear" else
                        f'<radialGradient id="{i}" gradientUnits="userSpaceOnUse" cx="{g[0]}" cy="{g[1]}" r="{g[2]}">{st}</radialGradient>')
            f = f"url(#{i})"
        else:
            f = fill or "none"
        a = f' fill-opacity="{o["fa"]}"' if "fa" in o else ""
        if "stroke" in o:
            a += f' stroke="{o["stroke"]}" stroke-width="{o["sw"]}" stroke-linecap="round" stroke-opacity="{o.get("sa", 1)}"'
        s += f'<path d="{d}" fill="{f}"{a}/>\n'
    return s

def svg(viewbox, w, h, groups):
    defs, body = [], ""
    for t, shapes in groups:
        body += f'<g transform="{t}">\n{svg_shapes(shapes, defs)}</g>\n' if t else svg_shapes(shapes, defs)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{viewbox}" width="{w}" height="{h}">\n<defs>{"".join(defs)}</defs>\n{body}</svg>\n'

def shoot(html, out, w, h):
    with tempfile.TemporaryDirectory() as t:
        raw = Path(t) / "raw.png"
        subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={t}/p",
                        f"--window-size={w},{h}", "--virtual-time-budget=2500", f"--screenshot={raw}", html.as_uri()],
                       check=True, capture_output=True, timeout=60)
        # Play verlangt PNG ohne Alphakanal.
        subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", str(raw), "-pix_fmt", "rgb24", str(out)], check=True)

def main():
    tilt = {"pivotX": 54, "pivotY": 53, "rotation": -4}
    sky, hills = landscape(108, 108, 77, 1, ((.235, .775), ()))
    back = (sky + stars(20, 108, 3, 50, .5, 8, (54, 52, 26)) + small(27.5, 36, 5, -6, .9) + small(80.5, 33, 4.2, 6, .85)
            + hills + [glow(54, 55, 40)])
    vd("ic_launcher_background.xml", 108,
       "Hintergrund des Launcher-Icons: Abendhimmel und Hügel der Startseite, zwei ferne\n    Laternen und der Schein der großen. Läuft bis an den 108-dp-Rand (Parallax).", [(None, back)])
    vd("ic_launcher_foreground.xml", 108,
       "Vordergrund des Launcher-Icons: Himmelslaterne mit S wie Silbo, in der 66-dp-Safe-Zone.\n    Der Buchstabe ist Silbo Fibel Bold als Pfad.", [(tilt, lantern())])
    vd("ic_launcher_monochrome.xml", 108,
       "Monochrom-Ebene für Themed Icons (Android 13+): die Laterne als Fläche, das S\n    ausgestanzt (evenOdd). Der Launcher färbt sie ein.",
       [(tilt, [(BODY.replace("69.8,75 C60.5,78 47.5,78 38.2,75", "70.4,73 C60.5,75.8 47.5,75.8 37.6,73") + " " + LETTER(), "#000000", dict(rule=1)),
                ("M38.2,77.4 C47.4,80.4 60.6,80.4 69.8,77.4", None, dict(stroke="#000000", sw=2.4))])])
    vd("splash_lantern.xml", 288,
       "Startbild: dieselbe Laterne wie im Launcher-Icon, ohne Landschaft, auf DuskSkyTop.\n    Sichtbar ist nur ein Kreis mit Durchmesser 192 um die Mitte (Android 12+); auch der\n    Schein läuft darin auf null aus, sonst zeichnet die Maske eine Kante.",
       [(None, [(circle(x, y, r), "#F8F9F8", dict(fa=a)) for x, y, r, a in
          ((78, 104, 1.7, .7), (101, 79, 1.1, .5), (196, 86, 1.5, .6), (216, 118, 1, .45), (63, 136, 1, .4), (181, 64, .9, .4))]
         + [glow(144, 144, 95, .42)]),
        ({"translateX": 90, "translateY": 91, "scaleX": 2.05, "scaleY": 2.05, "pivotX": 54, "pivotY": 53, "rotation": -4}, lantern())])
    icon = svg("18 18 72 72", 512, 512, [("", back), ("rotate(-4 54 53)", lantern())])
    (STORE / "icon.svg").write_text("<!-- Erzeugt von tools/icon/make_icon.py: die Ebenen des Launcher-Icons, sichtbarer 72er-Ausschnitt. -->\n" + icon)

    fsky, fhills = landscape(1024, 500, 375, 5, ((.955,), (.5, .86)))
    wide = svg("0 0 1024 500", 1024, 500, [
        ("", fsky + stars(60, 1024, 8, 235, 2.3, 7, (245, 215, 150)) + small(62, 72, 42, -6, .9) + small(436, 58, 32, 5, .85)
         + small(905, 58, 40, 4) + small(462, 262, 25, -4, .75) + fhills + [glow(245, 228, 265)]),
        ("translate(245 222) rotate(-4) scale(5.1) translate(-54 -53)", lantern())])
    page = STORE / "feature-graphic.html"
    page.write_text('<!doctype html>\n<!-- Erzeugt von tools/icon/make_icon.py. Quelle von feature-graphic-1024x500.png. -->\n<meta charset="utf-8">\n'
                    '<style>@font-face{font-family:B;src:url(../../../app/src/main/res/font/baloo2.ttf);font-weight:400 800}\n'
                    'html,body{margin:0;width:1024px;height:500px;overflow:hidden}svg{position:absolute;inset:0}\n'
                    '.t{position:absolute;left:508px;top:88px;font-family:B;color:#F8F1DF}.t b{display:block;font-weight:800;font-size:158px;line-height:1}\n'
                    '.t span{display:block;font-weight:600;font-size:38px;line-height:1.1;margin:2px 0 0 7px;color:#F6E3C2}</style>\n'
                    + wide + '<div class="t"><b>Silbo</b><span>Silbe für Silbe zum Lesen</span></div>\n')
    if "--no-png" in sys.argv:
        return
    with tempfile.TemporaryDirectory() as t:
        h = Path(t) / "i.html"
        h.write_text("<style>*{margin:0}svg{display:block}</style>" + icon)
        shoot(h, STORE / "icon-512.png", 512, 512)
    shoot(page, STORE / "feature-graphic-1024x500.png", 1024, 500)
    shutil.copy(STORE / "icon-512.png", PLAY / "icon/1.png")
    shutil.copy(STORE / "feature-graphic-1024x500.png", PLAY / "feature-graphic/1.png")

if __name__ == "__main__":
    main()
