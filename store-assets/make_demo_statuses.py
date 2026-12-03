"""Generates demo "statuses" (artwork photos + short videos) used only for store screenshots,
so no real person's status ever appears in the listing.
Run: python store-assets/make_demo_statuses.py OUT_DIR   (needs: pip install pillow imageio-ffmpeg)
"""
import math
import random
import subprocess
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

RS = Image.Resampling
W, H = 1080, 1920
FONTS = Path("C:/Windows/Fonts")
OUT = Path(sys.argv[1] if len(sys.argv) > 1 else "demo")
OUT.mkdir(parents=True, exist_ok=True)
random.seed(7)


def font(name, size):
    return ImageFont.truetype(str(FONTS / name), size)


def vgrad(colors, w=W, h=H):
    small = Image.new("RGB", (1, 256))
    px = small.load()
    n = len(colors) - 1
    for y in range(256):
        t = y / 255 * n
        i = min(int(t), n - 1)
        u = t - i
        a, b = colors[i], colors[i + 1]
        px[0, y] = tuple(int(a[k] + (b[k] - a[k]) * u) for k in range(3))
    return small.resize((w, h), RS.BICUBIC).convert("RGBA")


def dgrad(c1, c2, w=W, h=H):
    small = Image.new("RGB", (32, 56))
    px = small.load()
    for y in range(56):
        for x in range(32):
            t = (x / 31 * 0.4 + y / 55 * 0.6)
            px[x, y] = tuple(int(c1[k] + (c2[k] - c1[k]) * t) for k in range(3))
    return small.resize((w, h), RS.BICUBIC).convert("RGBA")


def glow(img, xy, r, color, alpha=120, blur=0.5):
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    x, y = xy
    ImageDraw.Draw(layer).ellipse([x - r, y - r, x + r, y + r], fill=color + (alpha,))
    img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(r * blur)))


def text_center(img, lines, fnt, fill, y, gap=1.15, shadow=True):
    d = ImageDraw.Draw(img)
    for line in lines:
        w = d.textlength(line, font=fnt)
        x = (img.width - w) / 2
        if shadow:
            sh = Image.new("RGBA", img.size, (0, 0, 0, 0))
            ImageDraw.Draw(sh).text((x, y + 6), line, font=fnt, fill=(0, 0, 0, 90))
            img.alpha_composite(sh.filter(ImageFilter.GaussianBlur(10)))
            d = ImageDraw.Draw(img)
        d.text((x, y), line, font=fnt, fill=fill)
        y += fnt.size * gap
    return y


def hills(img, base, color, amp, seed, step=6):
    rnd = random.Random(seed)
    ph = [rnd.random() * 6 for _ in range(3)]
    pts = [(0, H)]
    for x in range(0, W + step, step):
        y = base + amp * (0.6 * math.sin(x / 210 + ph[0]) + 0.3 * math.sin(x / 90 + ph[1]) + 0.1 * math.sin(x / 37 + ph[2]))
        pts.append((x, y))
    pts.append((W, H))
    ImageDraw.Draw(img).polygon(pts, fill=color)


def stars(img, n, top, bottom, seed=1):
    rnd = random.Random(seed)
    d = ImageDraw.Draw(img)
    for _ in range(n):
        x, y = rnd.uniform(0, W), rnd.uniform(top, bottom)
        r = rnd.choice([1.5, 2, 2.5, 3.5])
        a = rnd.randint(120, 255)
        d.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, a))


# ---------------------------------------------------------------- photos

def sunset():
    img = vgrad([(255, 120, 90), (255, 170, 110), (255, 214, 150)])
    glow(img, (540, 1050), 330, (255, 240, 200), 160)
    ImageDraw.Draw(img).ellipse([380, 890, 700, 1210], fill=(255, 236, 190))
    hills(img, 1180, (196, 84, 96), 90, 1)
    hills(img, 1330, (130, 52, 88), 110, 2)
    hills(img, 1500, (72, 30, 70), 120, 3)
    return img


def good_morning():
    img = dgrad((255, 196, 87), (255, 112, 112))
    glow(img, (850, 380), 260, (255, 255, 220), 150)
    d = ImageDraw.Draw(img)
    d.ellipse([720, 250, 980, 510], fill=(255, 250, 225))
    y = text_center(img, ["Good", "morning"], font("georgiab.ttf", 170), (255, 255, 255), 760, 1.05)
    text_center(img, ["Make today count."], font("segoeuisl.ttf", 64), (255, 245, 235), y + 40)
    return img


def chai():
    img = vgrad([(58, 34, 28), (96, 58, 42)])
    glow(img, (540, 900), 380, (255, 190, 120), 90)
    d = ImageDraw.Draw(img)
    # saucer, cup, handle, steam
    d.ellipse([290, 1180, 790, 1290], fill=(236, 226, 214))
    d.rounded_rectangle([370, 860, 710, 1230], radius=70, fill=(248, 242, 232))
    d.ellipse([370, 830, 710, 910], fill=(176, 108, 62))
    d.ellipse([385, 836, 695, 900], fill=(198, 132, 80))
    d.arc([660, 940, 820, 1120], -80, 80, fill=(248, 242, 232), width=34)
    for i, x in enumerate((470, 540, 610)):
        pts = [(x + 26 * math.sin(t / 12 + i), 790 - t * 4) for t in range(0, 60)]
        d.line(pts, fill=(255, 255, 255, 130), width=14, joint="curve")
    text_center(img, ["Chai time"], font("georgiab.ttf", 120), (255, 236, 214), 1420)
    text_center(img, ["and a little bit of sunshine"], font("segoeuisl.ttf", 56), (240, 210, 190), 1580, shadow=False)
    return img


def diwali():
    img = vgrad([(20, 10, 48), (60, 18, 70), (120, 40, 50)])
    stars(img, 160, 0, 900, 4)
    d = ImageDraw.Draw(img)
    for i, x in enumerate((240, 540, 840)):
        y = 1300 + (40 if i != 1 else 0)
        glow(img, (x, y - 150), 140, (255, 170, 60), 170)
        d = ImageDraw.Draw(img)
        d.pieslice([x - 130, y - 90, x + 130, y + 90], 0, 180, fill=(200, 90, 40))
        d.rectangle([x - 130, y - 6, x + 130, y + 6], fill=(240, 150, 70))
        d.polygon([(x, y - 190), (x - 34, y - 70), (x, y - 30), (x + 34, y - 70)], fill=(255, 214, 120))
        d.polygon([(x, y - 150), (x - 16, y - 80), (x, y - 50), (x + 16, y - 80)], fill=(255, 250, 220))
    text_center(img, ["Happy", "Diwali"], font("georgiab.ttf", 170), (255, 222, 150), 420, 1.05)
    return img


def beach():
    img = vgrad([(120, 200, 245), (176, 228, 250), (255, 236, 200)])
    glow(img, (790, 420), 140, (255, 255, 240), 200)
    ImageDraw.Draw(img).ellipse([720, 350, 860, 490], fill=(255, 253, 235))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 980, W, H], fill=(36, 160, 196))
    for k in range(9):
        y = 1010 + k * 70
        pts = [(x, y + 14 * math.sin(x / 70 + k)) for x in range(0, W + 10, 10)]
        d.line(pts, fill=(160, 226, 240), width=5)
    d.polygon([(0, 1540), (W, 1420), (W, H), (0, H)], fill=(247, 222, 170))
    pts = [(x, 1480 + 30 * math.sin(x / 120) - x * 0.1) for x in range(0, W + 10, 10)]
    d.line(pts, fill=(255, 255, 255), width=16)
    return img


def weekend():
    img = dgrad((20, 184, 166), (14, 116, 144))
    for i in range(7):
        glow(img, (random.randint(0, W), random.randint(0, H)), random.randint(90, 180), (255, 255, 255), 30)
    y = text_center(img, ["Weekend", "mode:"], font("segoeuib.ttf", 170), (255, 255, 255), 620, 1.05)
    d = ImageDraw.Draw(img)
    pill = font("segoeuib.ttf", 170)
    w = d.textlength("ON", font=pill)
    d.rounded_rectangle([(W - w) / 2 - 60, y + 10, (W + w) / 2 + 60, y + 240], radius=115, fill=(255, 214, 102))
    d.text(((W - w) / 2, y + 22), "ON", font=pill, fill=(14, 90, 110))
    return img


def birthday():
    img = vgrad([(255, 182, 213), (255, 214, 226)])
    rnd = random.Random(9)
    d = ImageDraw.Draw(img)
    for _ in range(90):
        x, y = rnd.uniform(0, W), rnd.uniform(0, H)
        c = rnd.choice([(255, 107, 107), (255, 206, 84), (96, 165, 250), (52, 211, 153), (167, 139, 250)])
        d.rounded_rectangle([x, y, x + 16, y + 34], radius=6, fill=c)
    d.rounded_rectangle([300, 1060, 780, 1400], radius=40, fill=(255, 250, 245))
    d.rounded_rectangle([300, 1060, 780, 1150], radius=40, fill=(244, 114, 182))
    for x in (400, 540, 680):
        d.rounded_rectangle([x - 14, 930, x + 14, 1060], radius=10, fill=(96, 165, 250))
        d.polygon([(x, 870), (x - 18, 920), (x, 940), (x + 18, 920)], fill=(255, 190, 70))
    text_center(img, ["Happy", "Birthday!"], font("georgiab.ttf", 160), (190, 40, 110), 420, 1.05, shadow=False)
    return img


def match_day():
    img = vgrad([(8, 24, 56), (16, 64, 96)])
    for x in (150, 930):
        glow(img, (x, 260), 170, (255, 255, 230), 180)
    d = ImageDraw.Draw(img)
    d.ellipse([-300, 1150, W + 300, 2300], fill=(34, 139, 74))
    d.ellipse([-120, 1290, W + 120, 2200], fill=(46, 160, 90))
    d.rounded_rectangle([470, 1350, 610, 1800], radius=10, fill=(214, 190, 140))
    ball = (540, 1080)
    d.ellipse([ball[0] - 90, ball[1] - 90, ball[0] + 90, ball[1] + 90], fill=(200, 30, 45))
    d.arc([ball[0] - 60, ball[1] - 100, ball[0] + 60, ball[1] + 100], 100, 260, fill=(255, 235, 235), width=8)
    text_center(img, ["Match", "day!"], font("impact.ttf", 190), (255, 255, 255), 420, 1.02)
    return img


def mountains_night():
    img = vgrad([(16, 20, 60), (48, 44, 110), (120, 90, 160)])
    stars(img, 260, 0, 1100, 11)
    d = ImageDraw.Draw(img)
    d.ellipse([720, 260, 860, 400], fill=(250, 246, 225))
    d.ellipse([755, 245, 895, 385], fill=(26, 30, 78))
    d.polygon([(0, 1400), (300, 900), (560, 1300), (800, 820), (W, 1250), (W, H), (0, H)], fill=(60, 52, 120))
    d.polygon([(800, 820), (740, 920), (790, 900), (830, 950), (860, 905)], fill=(230, 230, 250))
    d.polygon([(300, 900), (250, 980), (300, 960), (340, 1000)], fill=(230, 230, 250))
    hills(img, 1450, (34, 30, 80), 80, 12)
    return img


def monsoon():
    img = vgrad([(70, 90, 110), (110, 130, 146)])
    rnd = random.Random(5)
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    for _ in range(140):
        x, y, r = rnd.uniform(0, W), rnd.uniform(0, H), rnd.uniform(6, 22)
        d.ellipse([x - r, y - r * 1.2, x + r, y + r * 1.2], fill=(220, 235, 245, 110))
    for _ in range(220):
        x, y = rnd.uniform(0, W), rnd.uniform(0, H)
        d.line([(x, y), (x - 18, y + 70)], fill=(230, 240, 250, 70), width=3)
    img.alpha_composite(layer)
    text_center(img, ["Monsoon", "vibes"], font("georgiab.ttf", 160), (255, 255, 255), 760, 1.05)
    return img


def bauhaus():
    img = Image.new("RGBA", (W, H), (246, 238, 224, 255))
    d = ImageDraw.Draw(img)
    d.ellipse([140, 300, 940, 1100], fill=(232, 72, 60))
    d.rectangle([140, 1000, 540, 1700], fill=(30, 90, 120))
    d.pieslice([340, 900, 1140, 1700], 180, 360, fill=(250, 190, 60))
    d.rectangle([600, 1300, 940, 1700], fill=(30, 30, 40))
    return img


def city():
    img = vgrad([(255, 140, 120), (130, 70, 150), (30, 26, 70)])
    rnd = random.Random(3)
    d = ImageDraw.Draw(img)
    x = 0
    while x < W:
        w = rnd.randint(90, 170)
        h = rnd.randint(400, 1000)
        d.rectangle([x, H - h, x + w - 8, H], fill=(28, 22, 54))
        for wy in range(H - h + 30, H - 40, 46):
            for wx in range(x + 16, x + w - 24, 34):
                if rnd.random() < 0.45:
                    d.rectangle([wx, wy, wx + 14, wy + 22], fill=(255, 214, 120))
        x += w
    return img


def flowers():
    img = vgrad([(214, 236, 214), (180, 214, 190)])
    rnd = random.Random(21)
    d = ImageDraw.Draw(img)
    for _ in range(16):
        cx, cy, r = rnd.uniform(80, W - 80), rnd.uniform(200, H - 200), rnd.uniform(70, 130)
        if 700 < cy < 1180:  # keep the line of text readable
            cy += 520 if cy > 940 else -520
        c = rnd.choice([(244, 114, 182), (251, 146, 60), (250, 204, 21), (167, 139, 250)])
        for k in range(6):
            a = k / 6 * 2 * math.pi
            px, py = cx + r * 0.6 * math.cos(a), cy + r * 0.6 * math.sin(a)
            d.ellipse([px - r * 0.45, py - r * 0.45, px + r * 0.45, py + r * 0.45], fill=c)
        d.ellipse([cx - r * 0.3, cy - r * 0.3, cx + r * 0.3, cy + r * 0.3], fill=(255, 240, 200))
    text_center(img, ["Bloom where", "you are planted"], font("georgiai.ttf", 96), (40, 80, 50), 860, 1.2)
    return img


def quote():
    img = dgrad((99, 102, 241), (168, 85, 247))
    d = ImageDraw.Draw(img)
    d.text((140, 520), "\u201C", font=font("georgiab.ttf", 360), fill=(255, 255, 255, 120))
    text_center(img, ["Stay curious.", "Stay kind."], font("georgiab.ttf", 124), (255, 255, 255), 860, 1.25)
    text_center(img, ["\u2014 Monday energy"], font("segoeuisl.ttf", 56), (230, 220, 255), 1240, shadow=False)
    return img


PHOTOS = [sunset, good_morning, chai, diwali, beach, weekend, birthday, match_day,
          mountains_night, monsoon, bauhaus, city, flowers, quote]

# ---------------------------------------------------------------- videos
VW, VH, FPS, SECS = 720, 1280, 24, 4


def ffmpeg():
    import imageio_ffmpeg
    return imageio_ffmpeg.get_ffmpeg_exe()


def write_video(name, frame_fn):
    proc = subprocess.Popen(
        [ffmpeg(), "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{VW}x{VH}",
         "-r", str(FPS), "-i", "-", "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "23",
         "-movflags", "+faststart", str(OUT / name)],
        stdin=subprocess.PIPE)
    for i in range(FPS * SECS):
        proc.stdin.write(frame_fn(i / (FPS * SECS)).convert("RGB").tobytes())
    proc.stdin.close()
    proc.wait()


def synthwave(t):
    img = vgrad([(30, 10, 60), (120, 30, 120), (255, 110, 120)], VW, VH)
    d = ImageDraw.Draw(img)
    d.ellipse([210, 300, 510, 600], fill=(255, 200, 110))
    for k in range(5):
        y = 470 + k * 26
        d.rectangle([200, y, 520, y + 8 + k * 2], fill=(150, 40, 120))
    d.rectangle([0, 640, VW, VH], fill=(24, 8, 48))
    for k in range(16):
        y = 640 + ((k + t * 2) % 16) ** 2 * 2.6
        d.line([(0, y), (VW, y)], fill=(255, 80, 200), width=3)
    for k in range(-10, 11):
        d.line([(VW / 2 + k * 30, 640), (VW / 2 + k * 160, VH)], fill=(255, 80, 200), width=3)
    return img


def twinkle(t):
    img = vgrad([(8, 12, 40), (30, 30, 90)], VW, VH)
    rnd = random.Random(2)
    d = ImageDraw.Draw(img)
    for i in range(220):
        x, y = rnd.uniform(0, VW), rnd.uniform(0, VH)
        p = rnd.random()
        a = int(140 + 115 * math.sin(2 * math.pi * (t * 2 + p)))
        r = rnd.choice([1.2, 1.8, 2.6])
        d.ellipse([x - r, y - r, x + r, y + r], fill=(255, 255, 255, max(0, a)))
    sx = -100 + t * 1000
    d.line([(sx, 200 + t * 300), (sx - 160, 160 + t * 300)], fill=(255, 255, 255), width=4)
    d.ellipse([480, 160, 600, 280], fill=(250, 246, 225))
    return img


def lava(t):
    img = Image.new("RGBA", (VW, VH), (40, 10, 70, 255))
    for k, (c, r) in enumerate([((255, 90, 120), 260), ((255, 170, 60), 220), ((120, 80, 255), 280), ((40, 200, 200), 200)]):
        a = 2 * math.pi * (t + k / 4)
        glow(img, (VW / 2 + 200 * math.cos(a + k), VH / 2 + 380 * math.sin(a * 1 + k * 0.7)), r, c, 230, 0.6)
    return img


def waves(t):
    img = vgrad([(255, 190, 150), (255, 140, 140)], VW, VH)
    d = ImageDraw.Draw(img)
    d.ellipse([260, 360, 460, 560], fill=(255, 240, 210))
    for k in range(6):
        y0 = 640 + k * 110
        col = (40 + k * 12, 120 + k * 14, 170 + k * 10)
        pts = [(x, y0 + 26 * math.sin(x / 80 + 2 * math.pi * t + k)) for x in range(0, VW + 10, 10)] + [(VW, VH), (0, VH)]
        d.polygon(pts, fill=col)
    return img


VIDEOS = [("synthwave", synthwave), ("night_sky", twinkle), ("lava", lava), ("waves", waves)]

if __name__ == "__main__":
    for i, fn in enumerate(PHOTOS):
        fn().convert("RGB").save(OUT / f"IMG-demo-{i:02d}-{fn.__name__}.jpg", quality=90)
    for name, fn in VIDEOS:
        write_video(f"VID-demo-{name}.mp4", fn)
    print("done", len(PHOTOS), "photos", len(VIDEOS), "videos ->", OUT)
