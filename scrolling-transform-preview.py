from PIL import Image, ImageDraw, ImageFont
import math, os

W, H = 1680, 1240
img = Image.new("RGB", (W, H), (10, 12, 18))
d = ImageDraw.Draw(img, "RGBA")
FB = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
FR = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
if not os.path.exists(FR):
    FR = FB

def font(size, bold=True):
    return ImageFont.truetype(FB if bold else FR, size)

# title
d.text((80, 64), "捲動變形 TransformingLazyColumn", font=font(54), fill=(242, 245, 255))
d.text((80, 140), "Wear OS 圓形螢幕清單效果示意", font=font(34, False), fill=(160, 170, 195))

# watch body
cx, cy, R = 520, 680, 400
d.ellipse([cx-R-26, cy-R-26, cx+R+26, cy+R+26], fill=(38, 42, 52))
d.ellipse([cx-R-10, cy-R-10, cx+R+10, cy+R+10], fill=(16, 18, 24))
# crown
d.rounded_rectangle([cx+R+22, cy-70, cx+R+58, cy+70], radius=16, fill=(70, 76, 90))
# screen
d.ellipse([cx-R, cy-R, cx+R, cy+R], fill=(5, 7, 13))

# clip helper: draw items on overlay then mask circle
ov = Image.new("RGBA", (W, H), (0, 0, 0, 0))
o = ImageDraw.Draw(ov)

items = [
    # label, y offset, width, height, alpha, bg, fg, fontsize
    ("搜尋",     -318, 330, 74,  90,  (27, 36, 54),  (195, 202, 219), 34),
    ("Google",   -196, 520, 104, 170, (27, 36, 54),  (220, 228, 245), 42),
    ("書籤",       -52, 640, 132, 255, (8, 66, 160),  (211, 227, 253), 54),
    ("歷史紀錄",   104, 520, 104, 170, (27, 36, 54),  (220, 228, 245), 42),
    ("設定",       238, 330, 74,  90,  (27, 36, 54),  (195, 202, 219), 34),
]
for label, dy, w, h, a, bg, fg, fs in items:
    x0, y0 = cx - w/2, cy + dy
    o.rounded_rectangle([x0, y0, x0+w, y0+h], radius=h/2, fill=bg + (a,))
    # icon dot
    r = h*0.30
    o.ellipse([x0+26, y0+h/2-r, x0+26+2*r, y0+h/2+r], fill=(168, 199, 250, a))
    o.text((x0+26+2*r+24, y0+h/2), label, font=font(fs), fill=fg + (a,), anchor="lm")

# time text
o.text((cx, cy-R+52), "10:09", font=font(40), fill=(195, 202, 219, 255), anchor="mm")
# arc scrollbar (right edge)
o.arc([cx-R+18, cy-R+18, cx+R-18, cy+R-18], start=-38, end=38, fill=(70, 83, 109, 255), width=10)
o.arc([cx-R+18, cy-R+18, cx+R-18, cy+R-18], start=-14, end=14, fill=(168, 199, 250, 255), width=10)
# edge button bottom: circular segment with flat top edge
seg_top = cy + R - 78
half_chord = math.sqrt(max(R*R - (seg_top-cy)**2, 0))
pts = [(cx-half_chord, seg_top)]
for deg in range(0, 181, 3):
    # walk along bottom arc from left chord end to right chord end
    t = math.radians(180 - deg)
    # parametrize by angle from center, bottom half
    ang = math.atan2(seg_top-cy, -half_chord) + (math.atan2(seg_top-cy, half_chord) - math.atan2(seg_top-cy, -half_chord)) * deg/180
    pts.append((cx + R*math.cos(ang), cy + R*math.sin(ang)))
pts.append((cx+half_chord, seg_top))
o.polygon(pts, fill=(168, 199, 250, 255))
o.text((cx, seg_top+40), "開啟", font=font(36), fill=(6, 46, 111, 255), anchor="mm")

mask = Image.new("L", (W, H), 0)
ImageDraw.Draw(mask).ellipse([cx-R, cy-R, cx+R, cy+R], fill=255)
img.paste(Image.alpha_composite(img.convert("RGBA"), ov).convert("RGB"), (0, 0), mask)
d = ImageDraw.Draw(img, "RGBA")
d.ellipse([cx-R, cy-R, cx+R, cy+R], outline=(90, 100, 122), width=3)

# annotations
notes = [
    (cy-318+37, "靠近頂部", "縮小、變淡、收成膠囊", (150, 160, 185)),
    (cy-52+66,  "螢幕中央", "正常大小、完整顯示、焦點所在", (168, 199, 250)),
    (cy+238+37, "靠近底部", "縮小、變淡，不被圓邊裁切", (150, 160, 185)),
]
ax = 1120
for y, title, desc, color in notes:
    d.line([(cx+330, y), (ax-40, y)], fill=color + (160,), width=3)
    d.ellipse([cx+322, y-8, cx+338, y+8], fill=color)
    d.text((ax, y-46), title, font=font(44), fill=(242, 245, 255))
    d.text((ax, y+16), desc, font=font(32, False), fill=(170, 180, 205))

d.text((ax, 1080), "捲動時連續變化：", font=font(32, False), fill=(170, 180, 205))
d.text((ax, 1132), "移到中央放大，移到邊緣縮小。", font=font(32, False), fill=(170, 180, 205))

out = os.path.expanduser("~/workspace/goals/wear-os-6-material-3/files/scrolling-transform-preview.png")
os.makedirs(os.path.dirname(out), exist_ok=True)
img.save(out)
print(out)
