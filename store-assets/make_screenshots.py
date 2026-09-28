"""Turns raw device captures (store-assets/raw) into 1080x1920 Play Store screenshots.
Run: python store-assets/make_screenshots.py   (needs: pip install pillow)
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).parent
RAW = ROOT / "raw"
OUT = ROOT / "screenshots"
OUT.mkdir(exist_ok=True)
FONTS = Path("C:/Windows/Fonts")
W, H = 1080, 1920
STATUS_BAR = 110  # px cropped off the top of each capture

PALETTES = {
    "aurora": [(0x3B, 0x16, 0x8C), (0x9D, 0x17, 0x7A), (0x0B, 0x7A, 0x93)],
    "ember": [(0x8A, 0x1C, 0x14), (0xC2, 0x41, 0x0C), (0x9D, 0x17, 0x4D)],
    "orchid": [(0x86, 0x19, 0x8F), (0xBE, 0x18, 0x5D), (0x5B, 0x21, 0xB6)],
}

SHOTS = [
    ("01_home", "f_home", "aurora", "Every status,\nbeautifully kept", "Browse, filter and save in a single tap"),
    ("02_bulk", "f_select", "aurora", "Save one, many\nor all at once", "Multi-select and bulk save"),
    ("03_viewer", "f_viewer2", "aurora", "Full-screen\nviewer", "Swipe, pinch to zoom, see time left"),
    ("04_video", "f_viewer", "aurora", "Videos & GIFs,\nplayed smoothly", "Built-in player, loops automatically"),
    ("05_gallery", "f_saved", "aurora", "Your folder,\nyour rules", "Saves to a folder you choose, even SD card"),
    ("06_themes", "f_settings_light", "orchid", "Six handcrafted\nthemes", "Light, dark, pure black and Material You"),
    ("07_ember", "f_home_ember", "ember", "Auto-save\nwhat's new", "Never miss a status again"),
    ("08_private", "s02", "aurora", "Private\nby design", "100% offline. No ads. No tracking."),
]


def gradient(colors):
    small = Image.new("RGB", (64, 114))
    px = small.load()
    for y in range(114):
        for x in range(64):
            t = (x / 63 * 0.45 + y / 113 * 0.55)
            if t < 0.5:
                a, b, u = colors[0], colors[1], t / 0.5
            else:
                a, b, u = colors[1], colors[2], (t - 0.5) / 0.5
            px[x, y] = tuple(int(a[i] + (b[i] - a[i]) * u) for i in range(3))
    return small.resize((W, H), Image.BICUBIC).convert("RGBA")


def glow(img, center, radius, color, alpha):
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    cx, cy = center
    ImageDraw.Draw(layer).ellipse([cx - radius, cy - radius, cx + radius, cy + radius], fill=color + (alpha,))
    img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(radius * 0.5)))


def rounded_mask(size, radius):
    m = Image.new("L", size, 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, size[0] - 1, size[1] - 1], radius=radius, fill=255)
    return m


def compose(out_name, raw, palette, title, subtitle):
    img = gradient(PALETTES[palette])
    glow(img, (160, 180), 420, (255, 255, 255), 40)
    glow(img, (980, 1500), 460, (255, 255, 255), 28)

    d = ImageDraw.Draw(img)
    title_font = ImageFont.truetype(str(FONTS / "seguibl.ttf"), 84)
    sub_font = ImageFont.truetype(str(FONTS / "segoeui.ttf"), 38)
    y = 96
    for line in title.split("\n"):
        w = d.textlength(line, font=title_font)
        d.text(((W - w) / 2, y), line, font=title_font, fill="white")
        y += 100
    w = d.textlength(subtitle, font=sub_font)
    d.text(((W - w) / 2, y + 16), subtitle, font=sub_font, fill=(255, 255, 255, 225))

    # device
    shot = Image.open(RAW / f"{raw}.png").convert("RGB")
    shot = shot.crop((0, STATUS_BAR, shot.width, shot.height))
    screen_w = 680
    screen_h = int(shot.height * screen_w / shot.width)
    shot = shot.resize((screen_w, screen_h), Image.LANCZOS)
    bezel = 16
    radius = 64
    dev_w, dev_h = screen_w + bezel * 2, screen_h + bezel * 2
    dx = (W - dev_w) // 2
    dy = y + 84

    shadow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle([dx, dy + 30, dx + dev_w, dy + dev_h + 30], radius=radius + bezel, fill=(10, 0, 25, 150))
    img.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(40)))

    body = Image.new("RGBA", (dev_w, dev_h), (18, 16, 26, 255))
    img.paste(body, (dx, dy), rounded_mask((dev_w, dev_h), radius + bezel))
    img.paste(shot, (dx + bezel, dy + bezel), rounded_mask((screen_w, screen_h), radius))

    img.convert("RGB").save(OUT / f"{out_name}.png", optimize=True)


if __name__ == "__main__":
    for spec in SHOTS:
        compose(*spec)
    print("\n".join(sorted(p.name for p in OUT.iterdir())))
