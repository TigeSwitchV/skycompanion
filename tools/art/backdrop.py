import numpy as np, random, math, sys
from PIL import Image, ImageDraw, ImageFilter
W, H = 2560, 1440
rng = np.random.default_rng(7); random.seed(7)

def lerp(a, b, t): return a + (b - a) * t
def col(h): return np.array([int(h[i:i+2],16) for i in (0,2,4)], dtype=np.float32) / 255

yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
fx, fy = xx / W, yy / H

# 1. Sky: vertical gradient + soft radial glow above centre
top, mid, bot = col("05070F"), col("0C1430"), col("070A16")
t = fy[..., None]
img = np.where(t < 0.55, lerp(top, mid, (t / 0.55) ** 1.4), lerp(mid, bot, (t - 0.55) / 0.45))
d = np.sqrt(((fx - 0.5) * W / H) ** 2 + (fy - 0.42) ** 2)
img += col("2A3A7A")[None, None] * (np.exp(-(d / 0.42) ** 2) * 0.55)[..., None]

# 2. Nebula: fractal noise tinted purple / blue
def noise(scale, seed):
    r = np.random.default_rng(seed).random((max(2, H // scale), max(2, W // scale))).astype(np.float32)
    return np.asarray(Image.fromarray((r * 255).astype(np.uint8)).resize((W, H), Image.BICUBIC), dtype=np.float32) / 255
n = sum(noise(s, i) * w for i, (s, w) in enumerate([(320, .5), (160, .25), (80, .14), (40, .07), (20, .04)]))
n = np.clip((n - 0.45) * 2.2, 0, 1) ** 1.6
n2 = sum(noise(s, 10 + i) * w for i, (s, w) in enumerate([(300, .55), (150, .25), (75, .12), (36, .08)]))
n2 = np.clip((n2 - 0.48) * 2.4, 0, 1) ** 1.8
band = np.exp(-((fy - 0.30 - 0.12 * np.sin(fx * 3.2)) / 0.22) ** 2)
img += col("6B3FD1")[None, None] * (n * band * 0.38)[..., None]
img += col("2E7BFF")[None, None] * (n2 * band * 0.30)[..., None]

# 3. Stars with a little bloom
stars = np.zeros((H, W), np.float32)
for _ in range(1400):
    x, y = random.randrange(W), int(random.random() ** 1.6 * H * 0.75)
    stars[y, x] = random.random() ** 3 * 1.0 + 0.15
big = Image.fromarray((np.clip(stars, 0, 1) * 255).astype(np.uint8))
glow = np.asarray(big.filter(ImageFilter.GaussianBlur(2.2)), np.float32) / 255 * 3.5
img += (np.clip(stars, 0, 1) * 0.9 + glow)[..., None] * col("DDE6FF")[None, None] * 0.8

# 4. Crystals: gradient faces (dark base, glowing tip), glossy ridge, rim light, bloom
S = 2
CW, CH = W * S, H * S
crys = np.zeros((CH, CW, 4), np.float32)
glowA = np.zeros((H, W, 3), np.float32)
PURPLE, BLUE, PINK = (167, 123, 255), (90, 160, 255), (214, 130, 255)
def face(poly, c, f0, f1, base, axis, length, alpha=1.0):
    xs=[p[0] for p in poly]; ys=[p[1] for p in poly]
    x0,x1=max(0,int(min(xs))-2),min(CW,int(max(xs))+3); y0,y1=max(0,int(min(ys))-2),min(CH,int(max(ys))+3)
    if x1<=x0 or y1<=y0: return
    m=Image.new("L",(x1-x0,y1-y0),0); ImageDraw.Draw(m).polygon([(x-x0,y-y0) for x,y in poly],fill=255)
    m=np.asarray(m,np.float32)/255
    yy,xx=np.mgrid[y0:y1,x0:x1].astype(np.float32)
    t=np.clip(((xx-base[0])*axis[0]+(yy-base[1])*axis[1])/length,0,1)
    k=(f0+(f1-f0)*t**1.3)[...,None]
    rgb=np.array(c,np.float32)/255*k
    a=(m*alpha)[...,None]
    reg=crys[y0:y1,x0:x1]
    reg[...,:3]=reg[...,:3]*(1-a)+rgb*a; reg[...,3:]=reg[...,3:]*(1-a)+a
def stroke(pts, c, k):
    xs=[p[0] for p in pts]; ys=[p[1] for p in pts]
    x0,x1=max(0,int(min(xs))-4),min(CW,int(max(xs))+5); y0,y1=max(0,int(min(ys))-4),min(CH,int(max(ys))+5)
    if x1<=x0 or y1<=y0: return
    m=Image.new("L",(x1-x0,y1-y0),0); ImageDraw.Draw(m).line([(x-x0,y-y0) for x,y in pts],fill=255,width=3,joint="curve")
    a=(np.asarray(m,np.float32)/255*k)[...,None]
    rgb=np.minimum(1,(np.array(c,np.float32)+70)/255)
    reg=crys[y0:y1,x0:x1]; reg[...,:3]=reg[...,:3]*(1-a)+rgb*a; reg[...,3:]=np.maximum(reg[...,3:],a)
def crystal(bx, by, length, width, angle, c, bright=1.0):
    a = math.radians(angle); ux, uy = math.sin(a), -math.cos(a); px, py = -uy, ux
    sh = random.uniform(0.72, 0.84)
    tip = (bx + ux * length, by + uy * length)
    L = (bx - px * width, by - py * width); R = (bx + px * width, by + py * width)
    off = random.uniform(-0.25, 0.3)
    M = (bx + px * width * off, by + py * width * off)
    def up(p, f): return (p[0] + ux * length * f, p[1] + uy * length * f)
    Ls, Rs, Ms = up(L, sh), up(R, sh), up(M, sh * random.uniform(0.98, 1.04))
    P = lambda *pts: [(x * S, y * S) for x, y in pts]
    base = (bx * S, by * S); ax = (ux, uy); ln = length * S
    b = bright
    face(P(L, M, Ms, Ls), c, 0.10*b, 0.85*b, base, ax, ln)
    face(P(M, R, Rs, Ms), c, 0.05*b, 0.48*b, base, ax, ln)
    face(P(Ls, Ms, tip), c, 0.95*b, 1.35*b, base, ax, ln)
    face(P(Ms, Rs, tip), c, 0.55*b, 0.85*b, base, ax, ln)
    for pts, k in ((P(M, Ms, tip), 0.9), (P(L, Ls, tip), 0.5), (P(Ls, Ms, Rs), 0.4)):
        stroke(pts, c, k * min(1, b + 0.25))
    gl.append((P(L, R, Rs, tip, Ls), c, b))
edges, gl = [], []
def cluster(cx, cy, n, size, spread, palette, lean=0, bright=1.0):
    items = [(size * random.uniform(0.4, 1.0), lean + random.uniform(-spread, spread), cx + random.uniform(-size * .4, size * .4)) for _ in range(n)]
    for ln, ang, x in sorted(items, key=lambda k: k[0]):
        crystal(x, cy + random.uniform(-14, 14), ln, ln * random.uniform(0.10, 0.15), ang, random.choice(palette), bright)

cluster(560, 1330, 7, 260, 28, [BLUE, PURPLE], 10, 0.55)
cluster(2010, 1330, 7, 250, 28, [PURPLE, BLUE], -8, 0.55)
cluster(1290, 1365, 5, 120, 35, [BLUE, PURPLE], 0, 0.45)
cluster(240, 1440, 12, 640, 30, [PURPLE, PINK, BLUE], 14, 1.0)
cluster(2340, 1440, 12, 660, 30, [BLUE, PURPLE, PINK], -14, 1.0)
cluster(40, 1460, 5, 430, 18, [PURPLE], 32, 0.75)
cluster(2540, 1460, 5, 450, 18, [BLUE], -32, 0.75)

gimg = Image.new("RGB", (CW, CH), (0, 0, 0)); gdr = ImageDraw.Draw(gimg)
for pts, c, b in gl: gdr.polygon(pts, fill=tuple(int(ch * b) for ch in c))
crysI = Image.fromarray((np.clip(crys, 0, 1) * 255).astype(np.uint8), "RGBA").resize((W, H), Image.LANCZOS)
gimg = gimg.resize((W // 2, H // 2), Image.BILINEAR)
g1 = np.asarray(gimg.filter(ImageFilter.GaussianBlur(14)).resize((W, H), Image.BICUBIC), np.float32) / 255
g2 = np.asarray(gimg.filter(ImageFilter.GaussianBlur(60)).resize((W, H), Image.BICUBIC), np.float32) / 255
img += g1 * 0.35 + g2 * 0.55
cl = np.asarray(crysI, np.float32) / 255
img = img * (1 - cl[..., 3:4]) + cl[..., :3] * cl[..., 3:4]
# bloom from the brightest crystal parts
lum = np.clip(img.max(axis=2, keepdims=True) - 0.55, 0, 1) * img
bl = Image.fromarray((np.clip(lum, 0, 1) * 255).astype(np.uint8)).resize((W // 4, H // 4), Image.BILINEAR)
bl = np.asarray(bl.filter(ImageFilter.GaussianBlur(6)).resize((W, H), Image.BICUBIC), np.float32) / 255
img += bl * 1.2

# 5. Ground: soft dark rock floor with rim light from the crystals
pts = [(0, H)]
x = -40
while x < W + 80:
    pts.append((x, 1350 + 30 * math.sin(x / 260) + 18 * math.sin(x / 71) + random.uniform(-8, 8))); x += random.uniform(30, 70)
pts.append((W, H))
gr = Image.new("L", (W * 2, H * 2), 0); ImageDraw.Draw(gr).polygon([(a * 2, b * 2) for a, b in pts], fill=255)
gr = gr.resize((W, H), Image.LANCZOS)
gm = np.asarray(gr, np.float32)[..., None] / 255
inner = np.asarray(gr.filter(ImageFilter.GaussianBlur(6)), np.float32)[..., None] / 255
rimL = np.clip(gm - inner, 0, 1) * 4
ground = col("04060C")[None, None] * (1 + (1 - fy[..., None]) * 0.5)
img = img * (1 - gm) + ground * gm
side = np.clip(1 - np.abs(fx - 0.5) * 2.2, 0, 1)[..., None]
img += rimL * col("8C7BFF")[None, None] * (0.55 - side * 0.35)

# 6. Haze over the ground and floating motes
haze = np.exp(-((fy - 0.92) / 0.10) ** 2)[..., None]
img += haze * col("3B2F8F")[None, None] * 0.18
motes = Image.new("L", (W, H), 0); md = ImageDraw.Draw(motes)
for _ in range(90):
    x, y, r = random.uniform(0, W), random.uniform(H * 0.35, H * 0.95), random.uniform(1.5, 5)
    md.ellipse([x - r, y - r, x + r, y + r], fill=int(random.uniform(60, 200)))
m = np.asarray(motes.filter(ImageFilter.GaussianBlur(2.5)), np.float32)[..., None] / 255
img += m * col("B9A8FF")[None, None] * 0.55

# 7. Calm, darker centre for readable menus, vignette, dither
calm = np.exp(-(((fx - 0.5) / 0.20) ** 2 + ((fy - 0.55) / 0.42) ** 2))[..., None]
img *= 1 - calm * 0.25
v = np.sqrt(((fx - 0.5) * 1.2) ** 2 + (fy - 0.5) ** 2)
img *= (1 - np.clip(v - 0.35, 0, 1) * 0.9)[..., None]
img = np.clip(img, 0, 1) ** (1 / 1.05)
img = img * 255 + rng.uniform(-0.6, 0.6, img.shape)
out = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))
out.save(sys.argv[1], optimize=True)  # then: optipng -o7 -strip all (lossless, PF1); output goes to src/art/menus/backdrop.png
out.resize((1280, 720), Image.LANCZOS).save(sys.argv[2])
