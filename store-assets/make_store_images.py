"""Play Store images for the new look: phone + tablet screenshots and the feature graphic.

Inputs:  raw-phone/*.png (1080x2392 captures), raw-tablet/*.png (1600x2560), icon/icon_512.png
Outputs: screenshots-phone/ (1080x1920), screenshots-tablet/ (1440x2560), icon/feature_1024x500.png
Run:     python store-assets/make_store_images.py   (needs: pip install pillow)
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).parent
FONTS = Path("C:/Windows/Fonts")

# Brand colours, taken from the launcher icon background.
VIOLET = [(0x8B, 0x5C, 0xFF), (0x5E, 0x2F, 0xDB), (0xC2, 0x3B, 0x9A)]
LAVENDER = [(0xF4, 0xF0, 0xFF), (0xE6, 0xDD, 0xFF), (0xF6, 0xE3, 0xF1)]
INK = (0x1E, 0x14, 0x42)

PHONE = [
    # raw, out, background, title, subtitle
    ("01_home", "01_save", "violet", "Save statuses in one tap", "Photos and videos, newest first"),
    ("06_mixer", "02_mixer", "light", "Mix photos and videos", "Put them in one status and add a song"),
    ("07_photo", "03_photo", "violet", "Edit photos your way", "Filters, light, crop and captions"),
    ("11_video", "04_video", "light", "Quick video edits", "Filters, speed and mute"),
    ("09_cutout", "05_stickers", "violet", "Stickers from your photos", "Cut out a person with one switch"),
    ("10_text", "06_text", "light", "Write a text status", "Your words on a colour or gradient"),
    ("04_saved", "07_saved", "violet", "Saves sorted by person", "Kept in a folder you choose"),
    ("03_viewer", "08_viewer", "light", "See it before you save", "Swipe through, then save or repost"),
]

TABLET = [
    ("t01_home", "01_save", "violet", "Save statuses in one tap", "Photos and videos, newest first"),
    ("t02_create", "02_create", "light", "Everything to make a status", "Text, mixer, editors, stickers and more"),
    ("t07_text", "03_text", "violet", "Write a text status", "Your words on a colour or gradient"),
    ("t05_saved", "04_saved", "light", "Saves sorted by person", "Kept in a folder you choose"),
    ("t06_viewer", "05_viewer", "violet", "See it before you save", "Swipe through, then save or repost"),
]


def font(name, size):
    return ImageFont.truetype(str(FONTS / name), size)


def gradient(w, h, stops):
    sw, sh = 96, max(2, int(96 * h / w))
    small = Image.new("RGB", (sw, sh))
    px = small.load()
    for y in range(sh):
        for x in range(sw):
            t = x / (sw - 1) * 0.35 + y / (sh - 1) * 0.65
            a, b, u = (stops[0], stops[1], t / 0.6) if t < 0.6 else (stops[1], stops[2], (t - 0.6) / 0.4)
            px[x, y] = tuple(int(a[i] + (b[i] - a[i]) * u) for i in range(3))
    return small.resize((w, h), Image.BICUBIC).convert("RGBA")


def glow(img, center, radius, color, alpha):
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    cx, cy = center
    ImageDraw.Draw(layer).ellipse([cx - radius, cy - radius, cx + radius, cy + radius], fill=color + (alpha,))
    img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(radius * 0.5)))


def rounded_mask(size, radius):
    m = Image.new("L", size, 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, size[0] - 1, size[1] - 1], radius=radius, fill=255)
    return m


def background(w, h, style):
    if style == "violet":
        img = gradient(w, h, VIOLET)
        glow(img, (int(w * 0.15), int(h * 0.05)), int(w * 0.45), (255, 255, 255), 34)
        return img, (255, 255, 255), (255, 255, 255, 215)
    img = gradient(w, h, LAVENDER)
    glow(img, (int(w * 0.9), int(h * 0.1)), int(w * 0.4), (0xC9, 0xB6, 0xFF), 70)
    return img, INK, INK + (170,)


def device(img, shot, x, y, screen_w, bezel, radius, shadow_alpha):
    screen_h = int(shot.height * screen_w / shot.width)
    shot = shot.resize((screen_w, screen_h), Image.LANCZOS)
    dev_w, dev_h = screen_w + bezel * 2, screen_h + bezel * 2
    shadow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle(
        [x, y + bezel * 2, x + dev_w, y + dev_h + bezel * 2], radius=radius + bezel, fill=(20, 6, 50, shadow_alpha))
    img.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(bezel * 3)))
    body = Image.new("RGBA", (dev_w, dev_h), (22, 18, 32, 255))
    img.paste(body, (x, y), rounded_mask((dev_w, dev_h), radius + bezel))
    img.paste(shot, (x + bezel, y + bezel), rounded_mask((screen_w, screen_h), radius))


def framed(raw_path, out_path, style, title, subtitle, *, size, crop_top, title_px, sub_px, top, screen_w, bezel, radius):
    w, h = size
    img, title_fill, sub_fill = background(w, h, style)
    d = ImageDraw.Draw(img)
    tf, sf = font("segoeuib.ttf", title_px), font("segoeui.ttf", sub_px)
    d.text(((w - d.textlength(title, font=tf)) / 2, top), title, font=tf, fill=title_fill)
    sub_y = top + title_px * 1.3
    d.text(((w - d.textlength(subtitle, font=sf)) / 2, sub_y), subtitle, font=sf, fill=sub_fill)

    shot = Image.open(raw_path).convert("RGB")
    shot = shot.crop((0, crop_top, shot.width, shot.height))
    dev_y = int(sub_y + sub_px * 2.6)
    device(img, shot, (w - screen_w - bezel * 2) // 2, dev_y, screen_w, bezel, radius, 120 if style == "light" else 150)
    img.convert("RGB").save(out_path, optimize=True)


def make_phone():
    out = ROOT / "screenshots-phone"
    out.mkdir(exist_ok=True)
    for raw, name, style, title, sub in PHONE:
        framed(ROOT / "raw-phone" / f"{raw}.png", out / f"{name}.png", style, title, sub,
               size=(1080, 1920), crop_top=115, title_px=70, sub_px=36, top=118,
               screen_w=760, bezel=14, radius=58)


def make_tablet():
    out = ROOT / "screenshots-tablet"
    out.mkdir(exist_ok=True)
    for raw, name, style, title, sub in TABLET:
        framed(ROOT / "raw-tablet" / f"{raw}.png", out / f"{name}.png", style, title, sub,
               size=(1440, 2560), crop_top=60, title_px=92, sub_px=46, top=150,
               screen_w=1180, bezel=20, radius=44)


def make_feature():
    ss = 2
    w, h = 1024 * ss, 500 * ss
    img = gradient(w, h, VIOLET)
    glow(img, (int(w * 0.1), int(h * 0.05)), int(h * 0.9), (255, 255, 255), 30)
    glow(img, (int(w * 0.8), int(h * 0.9)), int(h * 0.8), (0xFF, 0x9E, 0xD8), 40)

    # App icon tile
    tile = 112 * ss
    icon = Image.open(ROOT / "icon" / "icon_512.png").convert("RGBA").resize((tile, tile), Image.LANCZOS)
    ix, iy = 64 * ss, 118 * ss
    sh = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle([ix, iy + 10 * ss, ix + tile, iy + tile + 10 * ss], radius=28 * ss, fill=(30, 6, 60, 110))
    img.alpha_composite(sh.filter(ImageFilter.GaussianBlur(14 * ss)))
    img.paste(icon, (ix, iy), rounded_mask((tile, tile), 28 * ss))

    d = ImageDraw.Draw(img)
    d.text((ix - 4 * ss, iy + tile + 18 * ss), "Glintbox", font=font("segoeuib.ttf", 74 * ss), fill="white")
    d.text((ix, iy + tile + 116 * ss), "Save, edit and make statuses", font=font("segoeui.ttf", 30 * ss),
           fill=(255, 255, 255, 225))

    # Two phones on the right, running off the bottom edge
    def phone(raw, x, y):
        shot = Image.open(ROOT / "raw-phone" / f"{raw}.png").convert("RGB")
        shot = shot.crop((0, 115, shot.width, shot.height))
        device(img, shot, x, y, 218 * ss, 7 * ss, 26 * ss, 140)

    phone("06_mixer", 560 * ss, 92 * ss)
    phone("07_photo", 790 * ss, 46 * ss)

    img.resize((1024, 500), Image.LANCZOS).convert("RGB").save(ROOT / "icon" / "feature_1024x500.png", optimize=True)


if __name__ == "__main__":
    make_phone()
    make_tablet()
    make_feature()
    print("done")
