"""Generates Play Store graphics: 512x512 icon and 1024x500 feature graphic.
Run: python store-assets/make_assets.py   (needs: pip install pillow)
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

OUT = Path(__file__).parent
SS = 4  # supersampling
STOPS = [(0.0, (0x5B, 0x21, 0xB6)), (0.55, (0xC0, 0x26, 0xD3)), (1.0, (0xF4, 0x3F, 0x5E))]


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def gradient_color(t):
    for (t0, c0), (t1, c1) in zip(STOPS, STOPS[1:]):
        if t <= t1:
            return lerp(c0, c1, (t - t0) / (t1 - t0))
    return STOPS[-1][1]


def diagonal_gradient(w, h):
    # Build a 1-D ramp then stretch/rotate cheaply: compute per-pixel on a small image and upscale.
    sw, sh = 256, max(2, int(256 * h / w))
    small = Image.new("RGB", (sw, sh))
    px = small.load()
    for y in range(sh):
        for x in range(sw):
            t = (x / (sw - 1) * w + y / (sh - 1) * h) / (w + h)
            px[x, y] = gradient_color(t)
    return small.resize((w, h), Image.BICUBIC)


def add_glow(img, center, radius, color, alpha):
    glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(glow)
    cx, cy = center
    d.ellipse([cx - radius, cy - radius, cx + radius, cy + radius], fill=color + (alpha,))
    glow = glow.filter(ImageFilter.GaussianBlur(radius * 0.45))
    img.alpha_composite(glow)


def quad(p0, c, p1, steps=40):
    pts = []
    for i in range(steps + 1):
        t = i / steps
        x = (1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * c[0] + t ** 2 * p1[0]
        y = (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * c[1] + t ** 2 * p1[1]
        pts.append((x, y))
    return pts


def sparkle(cx, cy, r, k=0.18):
    """4-point star matching the vector icon's quadratic curves."""
    o = r * k
    pts = []
    pts += quad((cx, cy - r), (cx + o, cy - o), (cx + r, cy))
    pts += quad((cx + r, cy), (cx + o, cy + o), (cx, cy + r))
    pts += quad((cx, cy + r), (cx - o, cy + o), (cx - r, cy))
    pts += quad((cx - r, cy), (cx - o, cy - o), (cx, cy - r))
    return pts


def draw_mark(d, ox, oy, s, color=(255, 255, 255, 255)):
    """Draws the Glintbox mark using the 108-unit icon viewport, scaled by s and offset."""
    P = lambda x, y: (ox + x * s, oy + y * s)
    w = 5 * s
    # rounded box
    d.rounded_rectangle([P(32, 40), P(70, 78)], radius=10 * s, outline=color, width=int(w))
    # arrow with round caps
    for a, b in [((51, 49), (51, 66)), ((43.5, 58.5), (51, 66)), ((51, 66), (58.5, 58.5))]:
        d.line([P(*a), P(*b)], fill=color, width=int(w))
        for pt in (a, b):
            x, y = P(*pt)
            d.ellipse([x - w / 2, y - w / 2, x + w / 2, y + w / 2], fill=color)
    # glints
    d.polygon([P(x, y) for x, y in [((p[0] - 0) / 1, p[1]) for p in sparkle(74, 34, 13)]], fill=color)
    small = color[:3] + (int(color[3] * 0.8),)
    d.polygon([P(*p) for p in sparkle(82, 52, 4.5)], fill=small)


def make_icon():
    size = 512 * SS
    img = diagonal_gradient(size, size).convert("RGBA")
    add_glow(img, (int(size * 0.25), int(size * 0.2)), int(size * 0.45), (0x22, 0xD3, 0xEE), 110)
    d = ImageDraw.Draw(img)
    # crop the 108 viewport to the mark: window x 15..99, y 9..93 (84 units)
    s = size / 84
    draw_mark(d, -15 * s, -9 * s, s)
    img = img.resize((512, 512), Image.LANCZOS).convert("RGB")
    img.save(OUT / "icon_512.png", optimize=True)


def make_feature():
    W, H = 1024 * SS, 500 * SS
    img = diagonal_gradient(W, H).convert("RGBA")
    add_glow(img, (int(W * 0.18), int(H * 0.15)), int(H * 0.8), (0x22, 0xD3, 0xEE), 90)
    add_glow(img, (int(W * 0.92), int(H * 0.95)), int(H * 0.7), (0xFB, 0xBF, 0x24), 70)
    # Translucent shapes go on their own layer, then get alpha-composited.
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    for cx, cy, r, a in [(0.60, 0.14, 24, 170), (0.94, 0.18, 15, 140), (0.50, 0.88, 11, 120), (0.96, 0.84, 20, 110)]:
        ld.polygon(sparkle(W * cx, H * cy, r * SS), fill=(255, 255, 255, a))

    tile = 290 * SS
    tx, ty = 80 * SS, (H - tile) // 2
    shadow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle([tx, ty + 18 * SS, tx + tile, ty + tile + 18 * SS], radius=70 * SS, fill=(40, 0, 60, 120))
    img.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(24 * SS)))
    ld.rounded_rectangle([tx, ty, tx + tile, ty + tile], radius=70 * SS, fill=(255, 255, 255, 46), outline=(255, 255, 255, 100), width=3 * SS)

    fonts = Path("C:/Windows/Fonts")
    title = ImageFont.truetype(str(fonts / "seguibl.ttf"), 112 * SS)
    tag = ImageFont.truetype(str(fonts / "segoeuisl.ttf"), 33 * SS)
    chip = ImageFont.truetype(str(fonts / "segoeuib.ttf"), 22 * SS)

    x = 420 * SS
    cx = x + 4 * SS
    chips = []
    for label in ["100% offline", "No ads", "6 themes"]:
        tw = ld.textlength(label, font=chip)
        pad = 18 * SS
        ld.rounded_rectangle([cx, 336 * SS, cx + tw + pad * 2, 380 * SS], radius=22 * SS, fill=(255, 255, 255, 50), outline=(255, 255, 255, 120), width=2 * SS)
        chips.append((cx + pad, label))
        cx += tw + pad * 2 + 12 * SS
    img.alpha_composite(layer)

    d = ImageDraw.Draw(img)
    s = tile / 84
    draw_mark(d, tx - 15 * s, ty - 9 * s, s)
    d.text((x, 122 * SS), "Glintbox", font=title, fill=(255, 255, 255, 255))
    d.text((x + 4 * SS, 262 * SS), "Keep the moments worth keeping.", font=tag, fill=(255, 255, 255, 255))
    for px, label in chips:
        d.text((px, 343 * SS), label, font=chip, fill=(255, 255, 255, 255))

    img = img.resize((1024, 500), Image.LANCZOS).convert("RGB")
    img.save(OUT / "feature_1024x500.png", optimize=True)


if __name__ == "__main__":
    make_icon()
    make_feature()
    print("done")
