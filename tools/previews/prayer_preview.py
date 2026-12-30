import sys
from PIL import Image, ImageDraw, ImageFont
src, out, fontdir = sys.argv[1], sys.argv[2], sys.argv[3]
W, H, R = 1062, 576, 56
old = Image.open(src).convert('RGB')
def F(w, s): return ImageFont.truetype(f'{fontdir}/alexandria_ar_{w}.ttf', s, layout_engine=ImageFont.Layout.RAQM)
img = Image.new('RGBA', (W, H), (0, 0, 0, 0))
# Body: cream gradient on top half, paper below, rounded card.
body = Image.new('RGB', (W, H), '#fffdf7')
d = ImageDraw.Draw(body)
top_h = 370
for y in range(top_h):
    t = y / top_h
    a = (0xfb, 0xf5, 0xe7); b = (0xf6, 0xea, 0xcc)
    d.line([(0, y), (W, y)], fill=tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3)))
# Mosque silhouette lifted from the old preview by its colour.
mask = Image.new('L', (260, 140), 0)
crop = old.crop((0, 296, 260, 436))
mp = mask.load(); cp = crop.load()
for x in range(260):
    for y in range(140):
        r, g, bb = cp[x, y]
        if abs(r - 0xd9) < 22 and abs(g - 0xcb) < 22 and abs(bb - 0xa4) < 26: mp[x, y] = 255
from PIL import ImageFilter
mask = mask.filter(ImageFilter.MinFilter(5)).filter(ImageFilter.MaxFilter(5))  # drops the old 1-3px hairline
body.paste(Image.new('RGB', (260, 140), '#dccfaa'), (0, top_h - 140 + 6), mask)
d = ImageDraw.Draw(body)
ink, sub, amber, line = '#123f46', '#355350', '#7f5007', '#b8a06a'
pad = 56
def rtext(x_right, y, s, font, fill):
    w = d.textlength(s, font=font, direction='rtl')
    d.text((x_right - w, y), s, font=font, fill=fill, direction='rtl')
rtext(W - pad, 40, 'القاهرة', F(700, 48), ink)
rtext(W - pad, 120, 'باقي على الفجر', F(500, 38), sub)
cd = '02:14:05'; f = F(800, 104)
d.text((W - pad - d.textlength(cd, font=f), 168), cd, font=f, fill=amber)
# Date on the other side, on the countdown's baseline row.
d.text((pad, 200), '18 رجب 1448 · الأحد 27 ديسمبر', font=F(400, 28), fill=sub, direction='rtl', anchor='la')
# The hairline with the brass dot, the logo's destination.
d.line([(pad + 220, top_h), (W - pad, top_h)], fill=line, width=3)
d.ellipse([W - pad - 260 - 12, top_h - 12, W - pad - 260 + 12, top_h + 12], fill=amber)
d.ellipse([W - pad - 260 - 5, top_h - 5, W - pad - 260 + 5, top_h + 5], fill='#fffdf7')
names = ['الفجر', 'الشروق', 'الظهر', 'العصر', 'المغرب', 'العشاء']
times = ['5:17', '6:50', '11:56', '2:44', '5:03', '6:26']
col = (W - 2 * pad) / 6
for i, (n, t) in enumerate(zip(names, times)):
    cx = W - pad - col * (i + 0.5)
    fn, ft = F(500, 32), F(700, 38)
    d.text((cx, 418), n, font=fn, fill=sub, anchor='ma', direction='rtl')
    d.text((cx, 470), t, font=ft, fill=ink if i else amber, anchor='ma')
m = Image.new('L', (W, H), 0); ImageDraw.Draw(m).rounded_rectangle([0, 0, W - 1, H - 1], R, fill=255)
img.paste(body, (0, 0), m)
img.save(out, optimize=True)
