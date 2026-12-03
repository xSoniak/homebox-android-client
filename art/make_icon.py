# SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
# SPDX-License-Identifier: AGPL-3.0-or-later

"""
Generuje ikonę aplikacji z jednego opisu kształtów:
  art/logo.svg                                   – źródło (podgląd, README)
  app/src/main/res/drawable/ic_launcher_foreground.xml  – ikona adaptacyjna (pierwszy plan)
  app/src/main/res/drawable/ic_launcher_monochrome.xml  – ikona motywu (Android 13+)

Pudełko: logo projektu HomeBox (https://github.com/sysadminsmedia/homebox, AGPL-3.0).
Robocik: własny rysunek tego projektu. Ikona – jak cały projekt – na licencji AGPL-3.0.
Uruchom z katalogu głównego repozytorium:  python3 art/make_icon.py
"""
import math, os

# Nagłówki licencji w wygenerowanych plikach (ikona używa pudełka z logo HomeBox).
SPDX_COPY = "SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors"
SPDX_LOGO = "SPDX-FileCopyrightText: HomeBox logo (box) by lakotelman, https://github.com/sysadminsmedia/homebox"
SPDX_LIC = "SPDX-License-Identifier: AGPL-3.0-or-later"

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# --- pudełko HomeBox (ścieżki z oryginalnego logo) ------------------------------------
BOX = [{'d': 'M9310.16 2560.9c245.302 249.894 419.711 539.916 565.373 845.231 47.039 98.872 36.229 215.514-28.2 304.05-64.391 88.536-172.099 134.676-280.631 120.28 0 .053-.039.053-.039.053', 'fill': '#808080', 'stroke': '#000', 'sw': 206.41}, {'d': 'M5401.56 487.044c-127.958 6.227-254.855 40.77-370.992 103.628-765.271 414.225-2397.450 1297.680-3193.030 1728.320-137.966 74.669-250.327 183.605-328.791 313.046l3963.090 2122.430s-249.048 416.428-470.593 786.926c-189.240 316.445-592.833 429.831-919.198 258.219l-2699.360-1419.320v2215.590c0 226.273 128.751 435.330 337.755 548.466 764.649 413.885 2620.970 1418.660 3385.590 1832.510 209.018 113.137 466.496 113.137 675.514 0 764.623-413.857 2620.940-1418.630 3385.590-1832.510 208.989-113.136 337.743-322.193 337.743-548.466v-3513.480c0-318.684-174.590-611.722-454.853-763.409-795.543-430.632-2427.750-1314.090-3193.020-1728.320-141.693-76.684-299.364-111.227-455.442-103.628', 'fill': '#dadada', 'stroke': '#000', 'sw': 206.42}, {'d': 'M5471.83 4754.46V504.71c-127.958 6.226-325.127 23.1-441.264 85.958-765.271 414.225-2397.45 1297.68-3193.03 1728.32-137.966 74.669-250.327 183.605-328.791 313.046l3963.09 2122.43Z', 'fill': '#808080', 'stroke': '#000', 'sw': 206.42}, {'d': 'm1459.34 2725.96-373.791 715.667c-177.166 339.292-46.417 758 292.375 936.167l4.75 2.5m0 0 2699.37 1419.29c326.374 171.625 729.916 58.25 919.165-258.208 221.542-370.5 470.583-786.917 470.583-786.917l-3963.04-2122.42-2.167 3.458-47.25 90.458', 'fill': '#dadada', 'stroke': '#000', 'sw': 206.42}, {'d': 'M5443.74 520.879v4149.79', 'fill': None, 'stroke': '#000', 'sw': 153.5}, {'d': 'M8951.41 4102.72c0-41.65-22.221-80.136-58.291-100.961-36.069-20.825-80.51-20.825-116.58 0l-2439.92 1408.69c-36.07 20.825-58.29 59.311-58.29 100.961V7058c0 41.65 22.22 80.136 58.29 100.961 36.07 20.825 80.51 20.825 116.58 0l2439.92-1408.69c36.07-20.825 58.291-59.312 58.291-100.962v-1546.59Z', 'fill': '#567f67', 'stroke': None, 'sw': 0.0}, {'d': 'M8951.41 4102.72c0-41.65-22.221-80.136-58.291-100.961-36.069-20.825-80.51-20.825-116.58 0l-2439.92 1408.69c-36.07 20.825-58.29 59.311-58.29 100.961V7058c0 41.65 22.22 80.136 58.29 100.961 36.07 20.825 80.51 20.825 116.58 0l2439.92-1408.69c36.07-20.825 58.291-59.312 58.291-100.962v-1546.59ZM6463.98 5551.29v1387.06l2301.77-1328.92V4222.37L6463.98 5551.29Z', 'fill': '#000', 'stroke': None, 'sw': 0.0}, {'d': 'M5443.76 9041.74v-4278.4', 'fill': None, 'stroke': '#000', 'sw': 206.44}, {'d': 'm5471.79 4773.86 3829.35-2188.22', 'fill': None, 'stroke': '#000', 'sw': 206.43}]

LIME, LIME_DARK = "#a4c639", "#7f9c25"
CX, TOP = 5460, 1700
CLIP = "M0 -2000H10817V2585H9301L5471 4754L1508 2632H0Z"  # wnętrze pudełka nad przednimi krawędziami


def circle(cx, cy, r):
    return ellipse(cx, cy, r, r)


def ellipse(cx, cy, rx, ry):
    return f"M{cx-rx} {cy}a{rx} {ry} 0 1 0 {2*rx} 0a{rx} {ry} 0 1 0 {-2*rx} 0Z"


def rrect(x, y, w, h, r):
    return (f"M{x+r} {y}H{x+w-r}A{r} {r} 0 0 1 {x+w} {y+r}V{y+h-r}A{r} {r} 0 0 1 {x+w-r} {y+h}"
            f"H{x+r}A{r} {r} 0 0 1 {x} {y+h-r}V{y+r}A{r} {r} 0 0 1 {x+r} {y}Z")


def line(x1, y1, x2, y2):
    return f"M{x1} {y1}L{x2} {y2}"


SW = 170  # grubość konturu robocika


def robot():
    t = TOP
    head = (f"M{CX-1350} {t+1900}C{CX-1450} {t+400} {CX-900} {t} {CX} {t}"
            f"C{CX+900} {t} {CX+1450} {t+400} {CX+1350} {t+1900}Z")
    body = f"M{CX-1700} {t+2050}Q{CX} {t+1750} {CX+1700} {t+2050}L{CX+1900} {t+3600}L{CX-1900} {t+3600}Z"
    return [
        dict(d=body, fill=LIME_DARK, stroke="#000", sw=SW),
        dict(d=line(CX+250, t+60, CX+650, t-650), fill=None, stroke="#000", sw=SW),
        dict(d=circle(CX+700, t-740, 210), fill=LIME, stroke="#000", sw=SW),
        dict(d=head, fill=LIME, stroke="#000", sw=SW),
        dict(d=ellipse(CX-520, t+1000, 210, 290), fill="#fff", stroke="#000", sw=SW, eye=True),
        dict(d=ellipse(CX+520, t+1000, 210, 290), fill="#fff", stroke="#000", sw=SW, eye=True),
        dict(d=circle(CX-470, t+1060, 95), fill="#000", stroke=None, sw=0),
        dict(d=circle(CX+570, t+1060, 95), fill="#000", stroke=None, sw=0),
        dict(d=f"M{CX-330} {t+1500}Q{CX} {t+1720} {CX+330} {t+1500}", fill=None, stroke="#000", sw=SW),
    ]


def arms():
    # Ręce oparte o przednie krawędzie pudełka (krawędzie nachylone ok. 28° i -29,5°).
    out = []
    for x, y, a in ((3700, 3830, 28.2), (7230, 3770, -29.5)):
        out.append(dict(group=dict(x=x, y=y, rot=a * 0.4),
                        d=rrect(-260, -900, 520, 1050, 260), fill=LIME, stroke="#000", sw=SW))
    return out


def layers():
    b = BOX
    return [b[0], b[1], b[2], b[4], dict(clip=CLIP, items=robot()), b[3], b[5], b[6], b[7], b[8]] + arms()


# --- zapis ---------------------------------------------------------------------------------
VIEW = (0, -1200, 10817, 10930)


def to_svg():
    def el(e):
        style = f"fill:{e['fill'] or 'none'};" + (f"stroke:{e['stroke']};stroke-width:{e['sw']}px" if e["stroke"] else "")
        p = f'<path d="{e["d"]}" style="{style}"/>'
        if "group" in e:
            g = e["group"]
            p = f'<g transform="translate({g["x"]} {g["y"]}) rotate({g["rot"]})">{p}</g>'
        return p
    body = []
    for e in layers():
        if "clip" in e:
            body.append('<g clip-path="url(#inside)">' + "".join(el(i) for i in e["items"]) + "</g>")
        else:
            body.append(el(e))
    return (f'<svg viewBox="{" ".join(map(str, VIEW))}" xmlns="http://www.w3.org/2000/svg" '
            f'style="fill-rule:evenodd;stroke-linecap:round;stroke-linejoin:round">'
            f'<defs><clipPath id="inside"><path d="{CLIP}"/></clipPath></defs>{"".join(body)}</svg>\n')


def to_vector(mono):
    # Ikona adaptacyjna: 108 dp, widoczny środek ok. 66 dp – logo zajmuje ok. 58% boku.
    side = VIEW[3] / 0.58
    tx, ty = (side - VIEW[2]) / 2, (side - VIEW[3]) / 2 - VIEW[1]

    def path(e, indent):
        fill, stroke = e["fill"], e["stroke"]
        if mono:  # ikona motywu: same kontury (system koloruje ją jednym kolorem)
            fill = "#000" if fill == "#000" else None
            stroke = "#000" if stroke else None
        a = [f'android:pathData="{e["d"]}"', 'android:fillType="evenOdd"']
        if fill:
            a.append(f'android:fillColor="{fill}"')
        if stroke:
            a += [f'android:strokeColor="{stroke}"', f'android:strokeWidth="{e["sw"]}"',
                  'android:strokeLineCap="round"', 'android:strokeLineJoin="round"']
        s = indent + "<path " + (" ".join(a)) + " />"
        if "group" in e:
            g = e["group"]
            s = (f'{indent}<group android:translateX="{g["x"]}" android:translateY="{g["y"]}" android:rotation="{g["rot"]:.2f}">\n'
                 f'  {s}\n{indent}</group>')
        return s

    out = ['<?xml version="1.0" encoding="utf-8"?>',
           "<!-- Wygenerowane przez art/make_icon.py – nie edytuj ręcznie. -->",
           f"<!-- {SPDX_COPY} -->",
           f"<!-- {SPDX_LOGO} -->",
           f"<!-- {SPDX_LIC} -->",
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    android:width="108dp" android:height="108dp"',
           f'    android:viewportWidth="{side:.0f}" android:viewportHeight="{side:.0f}">',
           f'    <group android:translateX="{tx:.0f}" android:translateY="{ty:.0f}">']
    for e in layers():
        if "clip" in e:
            out.append("        <group>")
            out.append(f'            <clip-path android:pathData="{e["clip"]}" />')
            out += [path(i, "            ") for i in e["items"]]
            out.append("        </group>")
        else:
            out.append(path(e, "        "))
    out += ["    </group>", "</vector>", ""]
    return "\n".join(out)


if __name__ == "__main__":
    open(os.path.join(ROOT, "art/logo.svg"), "w").write(
        f"<!-- {SPDX_COPY} -->\n<!-- {SPDX_LOGO} -->\n<!-- {SPDX_LIC} -->\n" + to_svg())
    res = os.path.join(ROOT, "app/src/main/res/drawable")
    open(os.path.join(res, "ic_launcher_foreground.xml"), "w").write(to_vector(mono=False))
    open(os.path.join(res, "ic_launcher_monochrome.xml"), "w").write(to_vector(mono=True))
    print("OK")
