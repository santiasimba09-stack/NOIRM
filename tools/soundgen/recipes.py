"""Every NOIRM sound, as a recipe. Each recipe takes a random generator and a variant number and
returns a mono float signal at 44.1 kHz. Variants differ in pitch, timing and random detail, so
the same hit never sounds exactly the same twice in a row.

The mood (docs/ART_STYLE.md): raw, tough, ink, high contrast. So: hard transients, a solid low
end, a short dark room, very little "sparkle", nothing cute or chiptune.

To tweak a sound: find its function below, change a number, and run
    python3 tools/soundgen/gen_sounds.py --only <event id>
"""
import numpy as np

from dsp import (SR, samples, t_axis, white, pink, brown, sine, saw, square, fm, glide, modal, bubble,
                 place, pad_to, tail_taper, env_ad, env_points, env_swell, smooth_random, fade, lowpass, highpass,
                 bandpass, peak, tilt, sweep_filter, biquad_bandpass, comb, saturate, resample, reverb,
                 mix, convolve, room_ir, norm)


# ------------------------------------------------------------------ shared pieces

def vary(rng, amount=0.06):
    """A random pitch/time factor around 1."""
    return 1 + rng.uniform(-amount, amount)


def click(rng, length=0.006, lo=1500, hi=9000):
    """A hard, very short transient: the 'edge' of a hit."""
    n = white(length, rng) * env_ad(length, 0.0003, length / 5)
    return bandpass(n, lo, hi, order=1)


def thump(freq0, freq1, seconds, tau):
    """A body thump: a low sine falling in pitch, gone quickly."""
    f = glide(freq0, freq1, seconds)
    return sine(f) * env_ad(seconds, 0.002, tau)


def body(x, much=0.5):
    """What is too low for small speakers, said again an octave or two higher (they hear the low note in it anyway)."""
    low = norm(lowpass(x, 105), 0)
    return x + much * np.max(np.abs(x)) * bandpass(saturate(low, 6) + 0.6 * np.abs(low), 95, 520)


def crack(rng, length=0.04, lo=300, hi=5000, tau=0.006):
    """One crack of rock or wood: a noise spike with a fast fall."""
    n = white(length, rng) * env_ad(length, 0.0005, tau)
    return bandpass(n, lo, hi, order=1)


def grains(seconds, rng, rate, make, wrap=False, density_env=None):
    """Scatter short grains (made by make(rng)) at random times: crackle, sand, debris, rain."""
    out = np.zeros(samples(seconds))
    t = 0.0
    while True:
        t += rng.exponential(1.0 / rate)
        if t >= seconds:
            break
        if density_env is not None and rng.random() > density_env(t / seconds):
            continue
        place(out, make(rng), int(t * SR), 1.0, wrap=wrap)
    return out


def whoosh(rng, seconds, f_lo, f_hi, peak_at=0.45, q=1.6, body=0.0):
    """Air pushed fast: noise through a band-pass that sweeps up then down, loudest mid-swing."""
    n = samples(seconds)
    x = np.linspace(0, 1, n)
    shape = np.exp(-((x - peak_at) / 0.22) ** 2)
    centers = f_lo + (f_hi - f_lo) * shape
    src = pink(seconds, rng) * 0.6 + white(seconds, rng) * 0.4
    out = sweep_filter(src, centers, q=q) * shape ** 1.3
    if body:
        out += lowpass(brown(seconds, rng), 250) * shape ** 2 * body
    return out


def loopify(x):
    """Removes any step at the loop point (the very end flows into the very start)."""
    return x - np.linspace(0, 1, len(x)) * (x[-1] - x[0])


# ------------------------------------------------------------------ hand seals

def seal_clap(rng, v):
    """Hands meeting: a dry cloth-and-skin clap with a little hollow body, soft and close."""
    p = vary(rng, 0.08)
    dur = 0.22
    rustle = bandpass(white(0.07, rng), 1800, 6500) * env_points(0.07, [(0, 0), (0.045, 1), (0.07, 0)])
    rustle = np.concatenate([rustle, np.zeros(samples(dur))])[:samples(dur)]
    slap = bandpass(white(0.05, rng), 700 * p, 3800 * p, order=2) * env_ad(0.05, 0.0006, 0.009)
    body = thump(260 * p, 190 * p, 0.06, 0.018)
    x = np.zeros(samples(dur))
    hit = int(0.05 * SR)
    place(x, rustle, 0, 0.18)
    place(x, slap, hit, 1.0)
    place(x, body, hit, 0.45)
    place(x, click(rng, 0.004, 2500, 9000), hit, 0.4)
    return reverb(x, rng, 0.25, 0.05, wet=0.12, brightness=6000)


def seal_complete(rng, v):
    """The seals lock: chakra rushes up through the hands, a soft whoosh with a low pulse."""
    p = vary(rng, 0.05)
    dur = 0.95
    air = whoosh(rng, dur, 350 * p, 2600 * p, peak_at=0.55, q=1.3)
    t = t_axis(dur)
    pulse_env = env_swell(dur, 0.55, power=2.2, release=0.18)
    pulse = (sine(glide(70 * p, 110 * p, dur)) + 0.4 * sine(glide(140 * p, 220 * p, dur))) * pulse_env
    shimmer = bandpass(white(dur, rng), 3000, 9000) * pulse_env ** 3 * 0.25
    x = mix((air, 1.0), (pulse, 0.55), (shimmer, 1.0))
    return reverb(saturate(x * 0.9, 1.5), rng, 0.8, 0.18, wet=0.2)


# ------------------------------------------------------------------ chakra

def chakra_charge(rng, v):
    """Chakra gathering (a seamless loop): a low, beating hum with breathing air around it."""
    p = vary(rng, 0.04)
    dur = 3.0  # the LFOs below complete whole cycles in 3 s, so the loop is seamless
    t = t_axis(dur)
    f0 = 73.3 * p
    hum = np.zeros_like(t)
    for k, (a, det) in enumerate([(1.0, 0.0), (0.55, 0.0), (0.35, 0.0), (0.22, 0.0)], start=1):
        fk = round(f0 * k * dur) / dur  # whole cycles per loop
        hum += a * np.sin(2 * np.pi * fk * t)
        beat = round((f0 * k + 1.0 + k * 0.33) * dur) / dur
        hum += a * 0.5 * np.sin(2 * np.pi * beat * t)
    swell = 0.75 + 0.25 * np.sin(2 * np.pi * (2 / dur) * t)
    air = bandpass(pink(dur, rng, circular=True), 600, 3200, circular=True)
    air *= 0.6 + 0.4 * np.sin(2 * np.pi * (3 / dur) * t + 1.0)
    x = saturate(hum * swell * 0.35, 1.8) + air * 0.08
    return loopify(lowpass(x, 3500, circular=True))


def chakra_release(rng, v):
    """Chakra let go: a punchy low burst and a blast of air sweeping down."""
    p = vary(rng, 0.06)
    dur = 1.0
    boom = thump(110 * p, 42 * p, 0.5, 0.12)
    n = samples(dur)
    centers = np.geomspace(4000 * p, 300 * p, n)
    blast = sweep_filter(white(dur, rng), centers, q=0.9) * env_ad(dur, 0.004, 0.18)
    x = mix((boom, 0.9), (blast, 0.8), (click(rng, 0.008, 800, 6000), 0.6))
    return reverb(saturate(x, 2.0), rng, 1.0, 0.22, wet=0.22)


# ------------------------------------------------------------------ combat

def hit_light(rng, v):
    """A fast jab or kick landing: a tight thump, a slap of cloth and a crisp edge."""
    p = vary(rng, 0.1)
    dur = 0.3
    body = thump(190 * p, 95 * p, 0.2, 0.04)
    slap = bandpass(white(0.08, rng), 900 * p, 4200 * p) * env_ad(0.08, 0.0006, 0.014)
    x = mix((body, 0.8), (slap, 1.1), (click(rng, 0.005, 2000, 9000), 0.8))
    x = pad_to(x, dur)
    return reverb(saturate(x, 2.4), rng, 0.3, 0.06, wet=0.1)


def hit_heavy(rng, v):
    """A heavy blow: deep thump with a crunchy mid, a cracking edge, and a short dark room."""
    p = vary(rng, 0.08)
    dur = 0.65
    body = thump(120 * p, 38 * p, 0.45, 0.11)
    crunch = bandpass(white(0.2, rng), 250 * p, 1600 * p) * env_ad(0.2, 0.001, 0.035)
    crunch = saturate(crunch * 3, 3)
    slap = bandpass(white(0.1, rng), 1200, 5000) * env_ad(0.1, 0.0005, 0.012)
    x = mix((body, 1.0), (crunch, 0.45), (slap, 0.5), (click(rng, 0.006, 1500, 8000), 0.6))
    x = pad_to(x, dur)
    return reverb(saturate(x, 2.8), rng, 0.6, 0.12, wet=0.16, brightness=3500)


def guard(rng, v):
    """A blow taken on the guard: a dull forearm knock, leather and a muffled thud."""
    p = vary(rng, 0.08)
    dur = 0.35
    knock = modal([310 * p, 720 * p, 1270 * p], [0.05, 0.025, 0.012], [1.0, 0.5, 0.25], dur, rng)
    body = thump(180 * p, 110 * p, 0.12, 0.03)
    leather = bandpass(white(0.06, rng), 600, 2600) * env_ad(0.06, 0.0008, 0.01)
    x = mix((knock, 0.5), (body, 0.8), (leather, 0.6))
    return reverb(saturate(x, 1.8), rng, 0.3, 0.06, wet=0.1)


def parry(rng, v):
    """A clean parry: a hard metallic clang (inharmonic bar partials) that rings out."""
    p = vary(rng, 0.07)
    dur = 1.3
    f0 = 520 * p
    ratios = [1.0, 2.756, 5.404, 8.933, 13.34, 1.51, 3.9]
    decays = [0.7, 0.45, 0.28, 0.16, 0.08, 0.35, 0.2]
    amps = [1.0, 0.7, 0.5, 0.35, 0.2, 0.3, 0.25]
    ring = modal([f0 * r for r in ratios], decays, amps, dur, rng, jitter=0.01)
    strike = bandpass(white(0.03, rng), 2000, 12000) * env_ad(0.03, 0.0003, 0.004)
    x = mix((ring, 0.6), (strike, 0.9), (thump(200, 120, 0.08, 0.02), 0.4))
    return reverb(saturate(x, 1.4), rng, 1.2, 0.3, wet=0.2, brightness=7000)


def just_frame(rng, v):
    """A perfect, just-in-time parry: a bright, clear ring hanging in the air."""
    p = vary(rng, 0.03)
    dur = 1.6
    bell = fm(1320 * p, 1.4, 2.5, dur, env_ad(dur, 0.001, 0.15)) * env_ad(dur, 0.001, 0.5)
    upper = sine(2640 * p * 1.003, dur) * env_ad(dur, 0.001, 0.3)
    x = mix((bell, 0.7), (upper, 0.25), (parry(rng, v), 0.5))
    return reverb(x, rng, 1.5, 0.45, wet=0.3, brightness=8000)


def posture_break(rng, v):
    """The guard caves in: a heavy crunch, splintering cracks and a falling metallic groan."""
    p = vary(rng, 0.06)
    dur = 1.0
    body = thump(95 * p, 35 * p, 0.6, 0.18)
    cracks = grains(0.25, rng, 70, lambda r: crack(r, 0.03, 400, 6000, 0.004) * r.uniform(0.3, 1))
    groan = modal([380 * p, 1050 * p, 1900 * p], [0.25, 0.12, 0.06], [1, 0.5, 0.3], dur, rng)
    groan *= 1.0
    fall = sine(glide(700 * p, 180 * p, dur)) * env_ad(dur, 0.01, 0.15) * 0.3
    x = mix((body, 1.0), (pad_to(cracks, dur), 0.7), (groan, 0.35), (fall, 0.6),
            (click(rng, 0.008, 1000, 8000), 0.7))
    return reverb(saturate(x, 2.5), rng, 0.9, 0.2, wet=0.2, brightness=4000)


def swing_light(rng, v):
    """A quick strike cutting air: short and bright."""
    p = vary(rng, 0.12)
    dur = 0.22 * vary(rng, 0.1)
    return whoosh(rng, dur, 700 * p, 3000 * p, peak_at=rng.uniform(0.4, 0.6), q=1.8)


def swing_heavy(rng, v):
    """A big swing: a deeper, longer rush of air with weight under it."""
    p = vary(rng, 0.1)
    dur = 0.42 * vary(rng, 0.1)
    return whoosh(rng, dur, 280 * p, 1500 * p, peak_at=rng.uniform(0.45, 0.6), q=1.4, body=0.6)


def body_thud(rng, v):
    """A body hitting the ground: a heavy low thud, cloth and a scatter of dirt."""
    p = vary(rng, 0.08)
    dur = 0.7
    body = thump(85 * p, 40 * p, 0.4, 0.09)
    mid = lowpass(white(0.15, rng), 900) * env_ad(0.15, 0.001, 0.03)
    dirt = grains(0.35, rng, 60, lambda r: crack(r, 0.02, 800, 4000, 0.003) * r.uniform(0.1, 0.5),
                  density_env=lambda u: 1 - u)
    x = mix((body, 1.0), (mid, 0.6), (place(np.zeros(samples(dur)), dirt, samples(0.02)), 0.5))
    return reverb(saturate(x, 2.2), rng, 0.5, 0.1, wet=0.12, brightness=3000)


def wall_splat(rng, v):
    """Slammed into a wall: a big impact, crumbling stone and a short boom."""
    p = vary(rng, 0.06)
    dur = 1.3
    body = thump(70 * p, 30 * p, 0.8, 0.2)
    mid = saturate(bandpass(white(0.3, rng), 150, 1200) * env_ad(0.3, 0.001, 0.05) * 3, 3)
    crumble = grains(0.9, rng, 45, lambda r: crack(r, 0.05, 200, 3500, r.uniform(0.004, 0.015)) * r.uniform(0.2, 0.8),
                     density_env=lambda u: (1 - u) ** 1.5)
    x = mix((body, 1.0), (mid, 0.5), (place(np.zeros(samples(dur)), crumble, samples(0.03)), 0.55),
            (click(rng, 0.01, 800, 7000), 0.7))
    return reverb(saturate(x, 2.6), rng, 1.0, 0.25, wet=0.2, brightness=3000)


# ------------------------------------------------------------------ weapons

def weapon_throw(rng, v):
    """A kunai or shuriken leaving the hand: a thin fast whoosh with a faint spinning whistle."""
    p = vary(rng, 0.1)
    dur = 0.28
    air = whoosh(rng, dur, 1400 * p, 5200 * p, peak_at=0.35, q=2.2)
    t = t_axis(dur)
    whistle = sine(2600 * p * (1 + 0.04 * np.sin(2 * np.pi * 38 * t))) * np.exp(-((t / dur - 0.35) / 0.25) ** 2)
    flick = bandpass(white(0.03, rng), 1500, 6000) * env_ad(0.03, 0.0005, 0.005)
    return mix((air, 1.0), (whistle, 0.08 + 0.06 * (v % 2)), (flick, 0.4))


def weapon_impact(rng, v):
    """A thrown blade biting home: a sharp tick, a woody thunk and a tiny metal shiver."""
    p = vary(rng, 0.1)
    dur = 0.4
    thunk = modal([380 * p, 900 * p, 1700 * p], [0.04, 0.02, 0.01], [1, 0.5, 0.3], dur, rng)
    shiver = modal([3100 * p, 4700 * p, 6900 * p], [0.12, 0.08, 0.05], [1, 0.7, 0.4], dur, rng, jitter=0.02)
    x = mix((thunk, 0.8), (shiver, 0.15), (click(rng, 0.004, 2000, 10000), 0.8), (thump(160, 90, 0.08, 0.02), 0.4))
    return reverb(saturate(x, 1.6), rng, 0.3, 0.06, wet=0.1)


def weapon_clash(rng, v):
    """Two blades meeting: a sharp metal strike, a scrape and a long bright ring."""
    p = vary(rng, 0.06)
    dur = 1.1
    f0 = 1150 * p
    ring = modal([f0 * r for r in (1.0, 1.73, 2.61, 3.47, 4.9, 6.3)], [0.55, 0.4, 0.3, 0.2, 0.12, 0.08],
                 [1, 0.8, 0.6, 0.5, 0.3, 0.2], dur, rng, jitter=0.02)
    scrape_len = 0.18
    scrape = bandpass(white(scrape_len, rng), 2500, 9000) * env_ad(scrape_len, 0.002, 0.05)
    scrape *= 0.6 + 0.4 * np.abs(np.sin(2 * np.pi * rng.uniform(70, 110) * t_axis(scrape_len)))
    x = mix((ring, 0.45), (pad_to(scrape, dur), 0.5), (click(rng, 0.004, 3000, 12000), 0.9))
    return reverb(saturate(x, 1.4), rng, 1.0, 0.25, wet=0.2, brightness=8000)


def _steel(rng, p, dur, f0=1900, long=1.0):
    """The ring of a thin blade."""
    return modal([f0 * p * r for r in (1.0, 1.51, 2.27, 3.1, 4.3)], [0.5 * long, 0.36 * long, 0.24 * long, 0.15 * long, 0.09 * long], [1, 0.7, 0.6, 0.35, 0.2], dur, rng, jitter=0.02)


def _wet(rng, dur, lo=250, hi=2600, tau=0.05):
    """Cloth and flesh giving way: a tearing noise in many small steps."""
    n = bandpass(white(dur, rng), lo, hi, order=1) * env_ad(dur, 0.002, tau)
    return n * (0.45 + 0.55 * np.abs(smooth_random(dur, rng, 160)))


def weapon_draw(rng, v):
    """A blade leaving its sheath: a rising scrape, a small ring as the tip comes free."""
    p, dur = vary(rng, 0.06), 0.75
    n, x = samples(0.24), np.linspace(0, 1, samples(0.24))
    scrape = sweep_filter(white(0.24, rng), 2200 + 4200 * x ** 1.5, q=2.5) * np.sin(np.pi * x) ** 0.6 * (0.6 + 0.4 * x)
    out = np.zeros(samples(dur))
    place(out, norm(scrape, 0), 0, 0.5)
    place(out, _steel(rng, p, 0.5, 2300), samples(0.2), 0.32)
    place(out, click(rng, 0.004, 3000, 12000), samples(0.2), 0.4)
    return reverb(out, rng, 0.5, 0.12, wet=0.12, brightness=8000)


def weapon_sheathe(rng, v):
    """The blade going home: a falling scrape and the guard's wooden click."""
    p, dur = vary(rng, 0.06), 0.5
    x = np.linspace(0, 1, samples(0.22))
    scrape = sweep_filter(white(0.22, rng), 5600 - 3600 * x, q=2.3) * np.sin(np.pi * x) ** 0.7
    out = np.zeros(samples(dur))
    place(out, norm(scrape, 0), 0, 0.36)
    place(out, modal([520 * p, 1240 * p, 2100 * p], [0.05, 0.03, 0.02], [1, 0.6, 0.3], 0.2, rng), samples(0.21), 0.9)
    place(out, thump(210, 120, 0.09, 0.02), samples(0.21), 0.6)
    return out


def weapon_draw_big(rng, v):
    """Something heavy lifted off a back: cloth, a strap, a low iron groan, and its weight arriving in two hands."""
    p, dur = vary(rng, 0.06), 1.1
    cloth = bandpass(pink(0.35, rng), 400, 3000) * env_swell(0.35, 0.5)
    iron = modal([140 * p, 331 * p, 612 * p, 960 * p], [0.5, 0.4, 0.25, 0.15], [1, 0.7, 0.4, 0.3], 0.8, rng, jitter=0.02)
    out = np.zeros(samples(dur))
    place(out, cloth, 0, 0.55)
    place(out, iron, samples(0.26), 0.5)
    place(out, thump(110, 55, 0.25, 0.06), samples(0.42), 0.9)
    place(out, click(rng, 0.008, 900, 5000), samples(0.42), 0.5)
    return reverb(body(out), rng, 0.6, 0.12, wet=0.12, brightness=3500)


def weapon_swing_blade(rng, v):
    """A sword's cut through air: thin, fast, with a hiss of steel in it."""
    p, dur = vary(rng, 0.1), 0.26 * vary(rng, 0.1)
    air = whoosh(rng, dur, 1000 * p, 4600 * p, peak_at=rng.uniform(0.42, 0.55), q=2.4)
    t = t_axis(dur)
    sing = sine(3300 * p * (1 + 0.05 * t / dur)) * np.exp(-((t / dur - 0.5) / 0.16) ** 2)
    return mix((norm(air, 0), 1.0), (sing, 0.05), (lowpass(air, 900), 0.5))


def weapon_swing_big(rng, v):
    """Twenty kilos of steel coming round: a long low rush, the air beating against the flat of it."""
    p, dur = vary(rng, 0.08), 0.62 * vary(rng, 0.08)
    air = norm(whoosh(rng, dur, 170 * p, 950 * p, peak_at=0.52, q=1.2, body=1.0), 0)
    t = t_axis(dur)
    beat = 0.62 + 0.38 * np.sin(2 * np.pi * np.cumsum(9 + 26 * np.exp(-((t / dur - 0.52) / 0.2) ** 2)) / SR)
    hum = modal([96 * p, 143 * p, 238 * p], [0.35, 0.28, 0.2], [1, 0.8, 0.4], dur, rng) * np.exp(-((t / dur - 0.5) / 0.22) ** 2)
    return body(mix((air * beat, 1.0), (hum, 0.4)))


def weapon_swing_pole(rng, v):
    """A staff or a spear's shaft: a hollow whup."""
    p, dur = vary(rng, 0.1), 0.34
    air = norm(whoosh(rng, dur, 330 * p, 1500 * p, peak_at=0.5, q=3.2, body=0.4), 0)
    return mix((air, 1.0), (whoosh(rng, dur, 700 * p, 2400 * p, peak_at=0.5, q=5), 0.6))


def weapon_swing_chain(rng, v):
    """A chain thrown out: links running over each other."""
    dur = 0.6
    links = grains(0.5, rng, 70, lambda r: modal([r.uniform(2300, 3900), r.uniform(4300, 7000)], [0.03, 0.02], [1, 0.6], 0.09, r) * r.uniform(0.2, 0.7), density_env=lambda u: 1 - u * 0.8)
    out = np.zeros(samples(dur))
    place(out, links, 0, 0.6)
    place(out, norm(whoosh(rng, 0.4, 500, 2200, q=1.8), 0), 0, 0.5)
    return out


def weapon_cut(rng, v):
    """A blade going through: the edge's hiss, cloth and flesh parting, a short thud under it."""
    p, dur = vary(rng, 0.1), 0.42
    out = np.zeros(samples(dur))
    place(out, _wet(rng, 0.2, 500, 5200, 0.045), 0, 1.6)
    place(out, bandpass(white(0.07, rng), 4000, 11000) * env_ad(0.07, 0.001, 0.016), 0, 0.6)
    place(out, thump(170 * p, 80 * p, 0.14, 0.035), samples(0.004), 0.8)
    place(out, _steel(rng, p, 0.3, 2700, 0.35), 0, 0.09)
    return reverb(saturate(out, 1.7), rng, 0.3, 0.06, wet=0.08)


def weapon_cut_deep(rng, v):
    """The cut that ends something: bone in it, and a beat of low weight."""
    p, dur = vary(rng, 0.07), 0.8
    out = np.zeros(samples(dur))
    place(out, _wet(rng, 0.34, 260, 4200, 0.08), 0, 1.7)
    place(out, thump(130 * p, 46 * p, 0.34, 0.09), 0, 1.2)
    for _ in range(3):
        place(out, crack(rng, 0.04, 500, 3600, 0.007), samples(rng.uniform(0.005, 0.05)), 0.8)
    place(out, _steel(rng, p, 0.6, 1500, 0.7), samples(0.01), 0.12)
    return reverb(body(saturate(out, 2.2)), rng, 0.5, 0.1, wet=0.12, brightness=4500)


def weapon_hit_big(rng, v):
    """A great blade landing: iron, ground and bone at once. It should be felt in the chair."""
    p, dur = vary(rng, 0.06), 1.3
    out = np.zeros(samples(dur))
    place(out, thump(120 * p, 34 * p, 0.6, 0.15), 0, 1.5)
    place(out, _wet(rng, 0.3, 200, 3000, 0.07), 0, 1.2)
    place(out, modal([118 * p, 283 * p, 517 * p, 866 * p, 1420 * p], [0.7, 0.5, 0.34, 0.2, 0.1], [1, 0.8, 0.6, 0.4, 0.3], 1.0, rng, jitter=0.03), 0, 0.5)
    for _ in range(5):
        place(out, crack(rng, 0.06, 250, 3000, 0.012), samples(rng.uniform(0.0, 0.09)), rng.uniform(0.5, 1.0))
    place(out, click(rng, 0.008, 1200, 9000), 0, 1.0)
    return reverb(body(saturate(out, 2.8), 0.7), rng, 0.9, 0.18, wet=0.2, brightness=3500)


def weapon_hit_wood(rng, v):
    """A staff or a club on a body: a hard dry knock."""
    p, dur = vary(rng, 0.08), 0.4
    out = np.zeros(samples(dur))
    place(out, modal([410 * p, 1030 * p, 1890 * p, 2700 * p], [0.05, 0.035, 0.02, 0.012], [1, 0.8, 0.5, 0.3], 0.3, rng), 0, 1.0)
    place(out, thump(180 * p, 70 * p, 0.2, 0.05), 0, 1.0)
    place(out, click(rng, 0.005, 1800, 9000), 0, 0.8)
    return reverb(saturate(out, 1.9), rng, 0.3, 0.06, wet=0.1)


def weapon_stab(rng, v):
    """A point going in: short, close, final."""
    p, dur = vary(rng, 0.1), 0.35
    out = np.zeros(samples(dur))
    place(out, _wet(rng, 0.12, 350, 3000, 0.028), 0, 1.7)
    place(out, thump(210 * p, 90 * p, 0.12, 0.03), 0, 1.0)
    place(out, bandpass(white(0.09, rng), 2500, 7000) * env_ad(0.09, 0.02, 0.02), samples(0.06), 0.25)
    return saturate(out, 1.8)


def weapon_fan_gust(rng, v):
    """A fan as tall as its owner beating the air once: the wall of wind it makes."""
    dur = 1.6
    t = t_axis(dur)
    wind = sweep_filter(pink(dur, rng), 260 + 900 * np.exp(-((t - 0.28) / 0.25) ** 2), q=0.9) * env_points(dur, [(0, 0), (0.24, 1), (0.6, 0.55), (dur, 0)])
    flap = thump(95, 38, 0.4, 0.1)
    return reverb(body(mix((norm(wind, 0), 1.0), (pad_to(flap, dur), 1.0), (pad_to(crack(rng, 0.05, 700, 5000, 0.01), dur), 0.7))), rng, 0.8, 0.2, wet=0.15)


def weapon_bow(rng, v):
    """A great bow let go: the string's slap, the limbs' groan, the arrow gone."""
    p, dur = vary(rng, 0.05), 0.7
    out = np.zeros(samples(dur))
    place(out, modal([92 * p, 187 * p, 366 * p, 640 * p], [0.22, 0.16, 0.1, 0.05], [1, 0.8, 0.5, 0.3], 0.5, rng), 0, 1.0)
    place(out, click(rng, 0.007, 1500, 9000), 0, 0.9)
    place(out, norm(whoosh(rng, 0.4, 900, 4200, peak_at=0.25, q=2), 0), 0, 0.5)
    return reverb(out, rng, 0.4, 0.08, wet=0.12)


def weapon_gun(rng, v):
    """Black powder: a flat ugly bang and its echo off everything."""
    dur = 1.8
    out = np.zeros(samples(dur))
    place(out, white(0.25, rng) * env_ad(0.25, 0.0003, 0.03), 0, 1.4)
    place(out, thump(150, 38, 0.5, 0.1), 0, 1.6)
    place(out, lowpass(pink(1.2, rng), 900) * env_ad(1.2, 0.004, 0.22), 0, 0.9)
    return reverb(body(saturate(out, 3.0)), rng, 1.6, 0.4, wet=0.3, brightness=3500)


def weapon_smoke(rng, v):
    """A smoke bomb: a pop and a long soft breath."""
    dur = 1.2
    puff = bandpass(pink(dur, rng), 250, 2600) * env_points(dur, [(0, 0), (0.03, 1), (0.3, 0.45), (dur, 0)])
    return mix((norm(puff, 0), 0.9), (pad_to(thump(240, 80, 0.12, 0.03), dur), 0.9), (pad_to(click(rng, 0.006, 900, 7000), dur), 0.8))


def weapon_flash(rng, v):
    """A flash bomb: a crack so sharp the ears close after it."""
    dur = 1.4
    t = t_axis(dur)
    out = pad_to(white(0.12, rng) * env_ad(0.12, 0.0002, 0.012), dur) * 1.5
    out = out + 0.10 * sine(6100.0, dur) * np.exp(-t / 0.5) * np.minimum(1, t / 0.02)
    return reverb(saturate(out, 2.0), rng, 0.6, 0.12, wet=0.15, brightness=10000)


def weapon_bell(rng, v):
    """A trap's little bell."""
    p, dur = vary(rng, 0.05), 1.0
    out = np.zeros(samples(dur))
    for i, at in enumerate((0, 0.13, 0.22)):
        place(out, modal([2900 * p, 4650 * p, 7100 * p], [0.35, 0.22, 0.1], [1, 0.5, 0.3], 0.7, rng), samples(at), 0.6 - 0.15 * i)
    return out


def weapon_forge(rng, v):
    """The smith's hammer: hot steel on an anvil."""
    p, dur = vary(rng, 0.05), 1.2
    ring = modal([820 * p, 1370 * p, 2240 * p, 3610 * p, 5200 * p], [0.5, 0.4, 0.3, 0.16, 0.1], [1, 0.8, 0.7, 0.4, 0.3], dur, rng, jitter=0.01)
    return reverb(mix((ring, 0.6), (pad_to(thump(180, 70, 0.2, 0.05), dur), 1.0), (pad_to(click(rng, 0.005, 2000, 12000), dur), 1.0)), rng, 0.8, 0.15, wet=0.15)


def weapon_quench(rng, v):
    """Red steel into water."""
    dur = 1.8
    hiss = bandpass(white(dur, rng), 1800, 9000) * env_points(dur, [(0, 0), (0.03, 1), (0.5, 0.5), (dur, 0)])
    bub = grains(1.4, rng, 45, lambda r: bubble(r.uniform(250, 900), 0.07) * r.uniform(0.2, 0.7))
    return mix((norm(hiss, 0), 0.6), (pad_to(bub, dur), 0.7))


def _beast(rng, dur, f, rough, env):
    t = t_axis(dur)
    pitch = f * (1 + 0.08 * smooth_random(dur, rng, 5)) * (1 + 0.02 * np.sin(2 * np.pi * rough * t))
    v = saw(pitch, harmonics=24) * (0.55 + 0.45 * np.maximum(0, np.sin(2 * np.pi * np.cumsum(rough * (1 + 0.1 * smooth_random(dur, rng, 9))) / SR)))
    return (bandpass(v, 180, 620) + 0.6 * bandpass(v, 900, 1700) + 0.25 * bandpass(white(dur, rng), 700, 3500)) * env


def shark_purr(rng, v):
    """The shark skin likes who holds it."""
    dur = 1.5
    return body(_beast(rng, dur, 58 * vary(rng, 0.05), 23, env_swell(dur, 0.45)))


def shark_growl(rng, v):
    """And this is what it says to somebody it doesn't."""
    dur = 1.1
    return reverb(body(saturate(_beast(rng, dur, 86 * vary(rng, 0.05), 38, env_points(dur, [(0, 0), (0.08, 1), (0.6, 0.8), (dur, 0)])), 2.4)), rng, 0.5, 0.1, wet=0.12)


def shark_eat(rng, v):
    """Teeth and a gulp: chakra going down."""
    dur = 0.7
    out = np.zeros(samples(dur))
    for at in (0.0, 0.1, 0.19):
        place(out, crack(rng, 0.05, 400, 3200, 0.01), samples(at), 0.9)
        place(out, _wet(rng, 0.09, 300, 2200, 0.025), samples(at), 0.9)
    place(out, sine(glide(330, 90, 0.2)) * env_ad(0.2, 0.01, 0.07), samples(0.36), 1.0)
    return body(out)


# ------------------------------------------------------------------ fire

def fire_roar(rng, v):
    """A torrent of flame: a deep breathing roar with a whoomph at the start and crackle inside."""
    p = vary(rng, 0.06)
    dur = 1.9
    whoomph = thump(90 * p, 45 * p, 0.4, 0.12)
    body = lowpass(brown(dur, rng) * 0.6 + pink(dur, rng) * 0.4, 1400 * p)
    flutter = 0.7 + 0.3 * smooth_random(dur, rng, 9)
    shape = env_points(dur, [(0, 0), (0.12, 1), (1.3, 0.85), (dur, 0)])
    roar = saturate(body * flutter * shape * 1.4, 2.0)
    crackle = grains(dur, rng, 25, lambda r: crack(r, 0.015, 1200, 7000, 0.0015) * r.uniform(0.2, 1))
    x = mix((roar, 0.8), (whoomph, 0.7), (crackle * shape, 0.35))
    return reverb(x, rng, 1.0, 0.25, wet=0.18, brightness=3500)


def fire_crackle(rng, v):
    """Burning: pops and snaps of different sizes over a soft low flutter."""
    p = vary(rng, 0.1)
    dur = 1.6
    bed = lowpass(brown(dur, rng), 500 * p) * (0.6 + 0.4 * smooth_random(dur, rng, 4)) * 0.25
    small = grains(dur, rng, 35, lambda r: crack(r, 0.012, 1500, 8000, 0.001) * r.uniform(0.1, 0.6))
    big = grains(dur, rng, 6, lambda r: crack(r, 0.04, 400, 5000, 0.004) * r.uniform(0.5, 1))
    x = mix((bed, 1.0), (small, 0.6), (big, 0.9))
    return fade(x, 0.05, 0.25)


def fire_burst(rng, v):
    """A fireball bursting: a fat whoomph, a blast that darkens as it spreads, then embers."""
    p = vary(rng, 0.07)
    dur = 1.4
    whoomph = thump(100 * p, 35 * p, 0.6, 0.14)
    n = samples(dur)
    blast = sweep_filter(pink(dur, rng) * 0.5 + white(dur, rng) * 0.5, np.geomspace(5000 * p, 350 * p, n), q=0.8)
    blast *= env_ad(dur, 0.003, 0.25)
    embers = grains(dur, rng, 18, lambda r: crack(r, 0.012, 2000, 8000, 0.0015) * r.uniform(0.1, 0.7),
                    density_env=lambda u: u)
    x = mix((whoomph, 0.9), (saturate(blast * 2, 2), 0.6), (embers, 0.4))
    return reverb(saturate(x, 2.0), rng, 1.2, 0.3, wet=0.2, brightness=3500)


# ------------------------------------------------------------------ water

def _bubbles(seconds, rng, rate, lo, hi, env=None):
    return grains(seconds, rng, rate, lambda r: bubble(r.uniform(lo, hi), 0.08, r.uniform(1.3, 2.0),
                                                       r.uniform(0.01, 0.035)) * r.uniform(0.2, 1), density_env=env)


def water_surge(rng, v):
    """A wave of water: a rushing body with churning bubbles, rising then rolling away."""
    p = vary(rng, 0.06)
    dur = 1.8
    n = samples(dur)
    shape = env_points(dur, [(0, 0), (0.35, 1), (1.1, 0.8), (dur, 0)])
    rush = sweep_filter(pink(dur, rng), 600 * p + 900 * p * (0.5 + 0.5 * smooth_random(dur, rng, 3)), q=0.9)
    churn = _bubbles(dur, rng, 90, 300 * p, 1400 * p)
    low = lowpass(brown(dur, rng), 220) * 0.5
    x = mix((rush * shape, 0.9), (churn * shape, 0.45), (low * shape, 0.6))
    return reverb(saturate(x, 1.5), rng, 0.8, 0.2, wet=0.15, brightness=4000)


def water_splash(rng, v):
    """Water hitting hard: a slap, a spray, a low plop and bubbles fizzing out."""
    p = vary(rng, 0.08)
    dur = 1.0
    slap = highpass(white(0.15, rng), 900) * env_ad(0.15, 0.001, 0.04)
    spray = bandpass(white(0.6, rng), 2500, 9000) * env_ad(0.6, 0.01, 0.12)
    plop = bubble(140 * p, 0.25, 1.8, 0.05)
    fizz = _bubbles(dur, rng, 70, 500 * p, 2500 * p, env=lambda u: (1 - u) ** 2)
    x = mix((slap, 0.8), (spray, 0.35), (plop, 0.8), (fizz, 0.45), (thump(120, 60, 0.15, 0.04), 0.5))
    return reverb(saturate(x, 1.5), rng, 0.6, 0.15, wet=0.15)


# ------------------------------------------------------------------ lightning

def lightning_crackle(rng, v):
    """Lightning held in the hand (a seamless loop): a harsh electric buzz full of spitting sparks."""
    p = vary(rng, 0.05)
    dur = 2.0
    t = t_axis(dur)
    f0 = round(96 * p * dur) / dur
    buzz = np.zeros_like(t)
    for k in range(1, 30):
        buzz += np.sin(2 * np.pi * f0 * k * t + rng.uniform(0, 6.28)) / k ** 0.7
    buzz = saturate(buzz * 0.4, 3)
    jitter = 0.5 + 0.5 * np.abs(smooth_random(dur, rng, 30, circular=True))
    buzz = highpass(buzz, 300, circular=True) * jitter
    sparks = grains(dur, rng, 55, lambda r: crack(r, 0.01, 3000, 14000, 0.0008) * r.uniform(0.2, 1), wrap=True)
    chirps = grains(dur, rng, 9, lambda r: sine(glide(r.uniform(2500, 5000), r.uniform(600, 1200), 0.05))
                    * env_ad(0.05, 0.001, 0.01) * r.uniform(0.3, 0.7), wrap=True)
    x = mix((buzz, 0.35), (sparks, 0.7), (chirps, 0.35))
    return loopify(highpass(x, 150, circular=True))


def lightning_snap(rng, v):
    """A lightning strike up close: a whip-crack, a sizzling zap, and a short rolling tail."""
    p = vary(rng, 0.08)
    dur = 0.9
    snap = highpass(white(0.02, rng), 1200) * env_ad(0.02, 0.0002, 0.003)
    zap = sine(glide(4200 * p, 180 * p, 0.12)) * env_ad(0.12, 0.0005, 0.04)
    zap = saturate(zap * 2, 3)
    fizz = bandpass(white(0.35, rng), 3000, 12000) * env_ad(0.35, 0.001, 0.07) * (0.5 + 0.5 * np.sign(
        np.sin(2 * np.pi * 70 * t_axis(0.35))))
    roll = lowpass(brown(dur, rng), 300) * env_points(dur, [(0, 0), (0.05, 1), (0.4, 0.4), (dur, 0)])
    x = mix((snap, 1.0), (zap, 0.5), (fizz, 0.5), (roll, 0.2), (thump(110, 45, 0.25, 0.06), 0.45))
    return reverb(saturate(x, 2.2), rng, 1.0, 0.22, wet=0.18, brightness=6000)


# ------------------------------------------------------------------ wind

def wind_gust(rng, v):
    """A blast of wind: a swelling rush whose pitch wanders, with a hollow whistle in it."""
    p = vary(rng, 0.08)
    dur = 1.6
    n = samples(dur)
    shape = env_points(dur, [(0, 0), (0.4, 1), (0.9, 0.9), (dur, 0)])
    centers = (500 + 350 * smooth_random(dur, rng, 2.5)) * p
    rush = sweep_filter(pink(dur, rng) * 0.7 + white(dur, rng) * 0.3, centers, q=1.4)
    hollow = sweep_filter(white(dur, rng), centers * 2.2, q=9)
    low = lowpass(brown(dur, rng), 160) * 0.6
    return mix((rush * shape, 1.0), (hollow * shape, 0.35), (low * shape, 0.5))


def wind_whistle(rng, v):
    """A slicing blade of wind: a sharp shrieking whistle that dives in pitch as it cuts past."""
    p = vary(rng, 0.08)
    dur = 0.65
    n = samples(dur)
    centers = np.geomspace(4200 * p, 1300 * p, n)
    shape = env_points(dur, [(0, 0), (0.08, 1), (0.3, 0.7), (dur, 0)])
    tone = sweep_filter(white(dur, rng), centers, q=14) * shape
    air = whoosh(rng, dur, 800 * p, 3500 * p, peak_at=0.2, q=1.5)
    edge = click(rng, 0.006, 3000, 12000)
    return mix((tone, 1.0), (air, 0.6), (edge, 0.4))


# ------------------------------------------------------------------ earth

def earth_rumble(rng, v):
    """The ground stirring: a deep shaking rumble with grinding stones."""
    p = vary(rng, 0.08)
    dur = 2.2
    shape = env_points(dur, [(0, 0), (0.3, 1), (1.5, 0.8), (dur, 0)])
    rumble = lowpass(brown(dur, rng), 160 * p) * (0.7 + 0.3 * smooth_random(dur, rng, 12))
    grind = bandpass(brown(dur, rng), 150, 900) * (0.5 + 0.5 * smooth_random(dur, rng, 20)) * 0.5
    stones = grains(dur, rng, 30, lambda r: crack(r, 0.04, 150, 2000, r.uniform(0.004, 0.012)) * r.uniform(0.1, 0.6))
    x = mix((saturate(rumble * 1.4, 2), 1.0), (grind, 0.6), (lowpass(stones, 1500), 0.15))
    return x * shape


def earth_crack(rng, v):
    """Rock splitting: a few hard cracks in a burst, a heavy thump and falling grit."""
    p = vary(rng, 0.08)
    dur = 1.0
    x = np.zeros(samples(dur))
    t = 0.0
    for i in range(rng.integers(3, 6)):
        place(x, crack(rng, 0.06, 200 * p, 4500 * p, rng.uniform(0.004, 0.01)) * (1.0 - i * 0.12), samples(t))
        t += rng.uniform(0.012, 0.04)
    body = thump(80 * p, 35 * p, 0.45, 0.1)
    grit = grains(0.7, rng, 40, lambda r: crack(r, 0.02, 800, 4000, 0.002) * r.uniform(0.05, 0.4),
                  density_env=lambda u: 1 - u)
    x = mix((x, 1.0), (body, 0.9), (place(np.zeros(samples(dur)), grit, samples(0.08)), 0.5))
    return reverb(saturate(x, 2.2), rng, 0.9, 0.2, wet=0.18, brightness=3000)


# ------------------------------------------------------------------ combined natures

def ice_shatter(rng, v):
    """Ice breaking apart: a glassy crack, then a spray of tiny ringing shards."""
    p = vary(rng, 0.06)
    dur = 1.2
    x = np.zeros(samples(dur))
    place(x, crack(rng, 0.03, 2000, 12000, 0.003), 0, 1.0)
    for _ in range(rng.integers(22, 34)):
        at = rng.exponential(0.12)
        if at >= dur - 0.2:
            continue
        f = rng.uniform(2500, 9000) * p
        shard = modal([f, f * 1.47, f * 2.31], [rng.uniform(0.02, 0.08)] * 3, [1, 0.5, 0.3], 0.25, rng)
        place(x, shard, samples(at), rng.uniform(0.15, 0.6) * np.exp(-at * 2))
    x = mix((x, 1.0), (thump(220, 120, 0.1, 0.02), 0.4))
    return reverb(x, rng, 1.0, 0.25, wet=0.22, brightness=9000)


def lava_hiss(rng, v):
    """Lava: a thick heavy hiss with slow, gloopy bubbles bursting underneath."""
    p = vary(rng, 0.07)
    dur = 1.8
    shape = env_points(dur, [(0, 0), (0.2, 1), (1.3, 0.8), (dur, 0)])
    hiss = bandpass(white(dur, rng), 2500, 9000) * (0.6 + 0.4 * smooth_random(dur, rng, 6)) * 0.4
    gloop = grains(dur, rng, 9, lambda r: bubble(r.uniform(70, 160) * p, 0.25, r.uniform(1.6, 2.6), r.uniform(0.04, 0.08))
                   * r.uniform(0.5, 1))
    rumble = lowpass(brown(dur, rng), 120) * 0.5
    pops = grains(dur, rng, 6, lambda r: crack(r, 0.03, 300, 2500, 0.006) * r.uniform(0.3, 0.8))
    x = mix((hiss * shape, 1.0), (saturate(gloop * 1.5, 2), 0.7), (rumble * shape, 0.7), (pops, 0.5))
    return reverb(x, rng, 0.8, 0.2, wet=0.15, brightness=4000)


def boil_steam(rng, v):
    """Boiling steam: pressure building into a scalding jet, with rolling bubbles under it."""
    p = vary(rng, 0.06)
    dur = 1.7
    n = samples(dur)
    shape = env_points(dur, [(0, 0), (0.5, 0.6), (0.65, 1), (1.3, 0.7), (dur, 0)])
    jet = sweep_filter(white(dur, rng), np.geomspace(1500 * p, 5000 * p, n), q=1.2) * shape
    whistle = sine(glide(1900 * p, 2600 * p, dur)) * shape ** 3 * 0.05
    boil = _bubbles(dur, rng, 120, 200 * p, 900 * p)
    return reverb(mix((jet, 0.8), (whistle, 1.0), (boil, 0.45)), rng, 0.8, 0.2, wet=0.15)


def storm_hum(rng, v):
    """The storm laser (a seamless loop): a pulsing electric drone with a high whine above it."""
    p = vary(rng, 0.04)
    dur = 2.0
    t = t_axis(dur)
    base = round(110 * p * dur) / dur
    drone = saw(np.full(len(t), base), harmonics=25) + saw(np.full(len(t), base + 1.5), harmonics=25)
    pulse = 0.65 + 0.35 * np.sin(2 * np.pi * (12 / dur) * t)
    whine_f = round(1760 * p * dur) / dur
    whine = np.sin(2 * np.pi * whine_f * t + 3 * np.sin(2 * np.pi * (14 / dur) * t))
    sparks = grains(dur, rng, 25, lambda r: crack(r, 0.008, 4000, 14000, 0.0007) * r.uniform(0.2, 0.7), wrap=True)
    x = mix((lowpass(saturate(drone * 0.4, 2), 2500, circular=True) * pulse, 0.6), (whine, 0.1), (sparks, 0.35))
    return loopify(highpass(x, 60, circular=True))


def explosion_boom(rng, v):
    """An explosion: a huge sub boom, a blast front, cracking debris and a rolling tail."""
    p = vary(rng, 0.06)
    dur = 2.6
    sub = thump(70 * p, 26 * p, 1.6, 0.45)
    n = samples(dur)
    blast = sweep_filter(white(dur, rng) * 0.5 + pink(dur, rng) * 0.5, np.geomspace(6000, 250, n), q=0.7)
    blast *= env_ad(dur, 0.002, 0.3)
    debris = grains(dur, rng, 30, lambda r: crack(r, 0.04, 300, 4000, r.uniform(0.003, 0.01)) * r.uniform(0.1, 0.6),
                    density_env=lambda u: np.exp(-u * 3))
    roll = lowpass(brown(dur, rng), 200) * env_points(dur, [(0, 0), (0.1, 1), (0.9, 0.5), (dur, 0)])
    x = mix((sub, 1.0), (saturate(blast * 2.5, 3), 0.7), (debris, 0.5), (roll, 0.6), (click(rng, 0.01, 500, 6000), 0.7))
    return reverb(saturate(x, 2.5), rng, 1.8, 0.5, wet=0.25, brightness=2500)


def scorch_sizzle(rng, v):
    """Scorching heat: an angry frying sizzle with tiny spits."""
    p = vary(rng, 0.08)
    dur = 1.4
    shape = env_points(dur, [(0, 0), (0.08, 1), (0.9, 0.8), (dur, 0)])
    fry = highpass(white(dur, rng), 3000 * p) * (0.4 + 0.6 * np.abs(smooth_random(dur, rng, 40))) * 0.45
    spits = grains(dur, rng, 80, lambda r: crack(r, 0.006, 3000, 12000, 0.0007) * r.uniform(0.2, 1))
    heat = bandpass(pink(dur, rng), 400, 1500) * 0.25
    return mix((fry * shape, 1.0), (spits * shape, 0.8), (heat * shape, 1.0))


def dust_hum(rng, v):
    """Dust Release: a pure, eerie chord that rises while matter crumbles to powder."""
    p = vary(rng, 0.03)
    dur = 1.9
    shape = env_points(dur, [(0, 0), (0.4, 1), (1.4, 0.9), (dur, 0)])
    chord = sum(a * sine(glide(f * p, f * p * 1.06, dur)) for f, a in ((220, 1.0), (330, 0.6), (440, 0.4), (660, 0.25)))
    rise = sine(glide(880 * p, 1760 * p, dur)) * env_swell(dur, 1.5, 2.0, 0.2) * 0.25
    grit = grains(dur, rng, 160, lambda r: bandpass(white(0.008, r), 3000, 12000) * env_ad(0.008, 0.0005, 0.002)
                  * r.uniform(0.1, 0.5), density_env=lambda u: u)
    x = mix((chord * shape * 0.35, 1.0), (rise, 1.0), (grit, 0.5))
    return reverb(x, rng, 1.2, 0.35, wet=0.25, brightness=7000)


def magnet_hiss(rng, v):
    """Iron sand: a dense metallic pour of grains, hissing as it swirls."""
    p = vary(rng, 0.08)
    dur = 1.5
    shape = env_points(dur, [(0, 0), (0.3, 1), (1.0, 0.85), (dur, 0)])
    sand = grains(dur, rng, 900, lambda r: bandpass(white(0.004, r), 1500, 9000) * env_ad(0.004, 0.0002, 0.0008)
                  * r.uniform(0.1, 1))
    sand = comb(sand, 1 / (620 * p), 0.6)
    swirl = sweep_filter(white(dur, rng), 1800 * p + 1200 * p * smooth_random(dur, rng, 3), q=3) * 0.4
    return mix((sand * shape, 1.0), (swirl * shape, 1.0), (lowpass(brown(dur, rng), 150) * shape, 0.3))


def wood_creak(rng, v):
    """Living wood bending: a slow, groaning stick-slip creak through hollow timber."""
    p = vary(rng, 0.1)
    dur = 1.3
    n = samples(dur)
    rate = 40 * p + 30 * p * (0.5 + 0.5 * smooth_random(dur, rng, 2))
    phase = np.cumsum(rate) / SR
    ticks = np.diff(np.floor(phase), prepend=0) > 0
    pulses = ticks.astype(float) * (0.5 + 0.5 * rng.random(n))
    pulses = lowpass(pulses, 3000)
    body = biquad_bandpass(pulses, 330 * p, 6) + 0.7 * biquad_bandpass(pulses, 820 * p, 8) + 0.4 * biquad_bandpass(pulses, 1650 * p, 10)
    shape = env_points(dur, [(0, 0), (0.15, 1), (1.0, 0.8), (dur, 0)])
    return reverb(saturate(body * shape * 3, 1.5), rng, 0.6, 0.12, wet=0.12, brightness=3000)


def wood_burst(rng, v):
    """Wood bursting out of the ground: splintering cracks over a heavy thump and a creak."""
    p = vary(rng, 0.08)
    dur = 1.3
    splinters = grains(0.35, rng, 60, lambda r: crack(r, 0.04, 300, 6000, r.uniform(0.003, 0.008)) * r.uniform(0.3, 1))
    body = thump(95 * p, 40 * p, 0.5, 0.12)
    creak = wood_creak(rng, v)[:samples(dur)]
    x = mix((pad_to(splinters, dur), 0.9), (body, 0.9), (creak, 0.3), (click(rng, 0.008, 600, 6000), 0.6))
    return reverb(saturate(x, 2.0), rng, 1.0, 0.25, wet=0.18, brightness=3500)


# ------------------------------------------------------------------ yin, yang, medical

def yin_swell(rng, v):
    """Yin: a dark, reversed swell, a low cluster sucked backwards into silence."""
    p = vary(rng, 0.04)
    dur = 1.7
    tone = sum(a * sine(f * p, dur) for f, a in ((55, 1.0), (65.4, 0.7), (82.4, 0.5), (110 * 1.007, 0.4), (155.6, 0.25)))
    air = bandpass(pink(dur, rng), 200, 1500) * 0.4
    struck = (tone * 0.4 + air) * env_ad(dur, 0.005, 0.5)
    wet = reverb(struck, rng, 1.6, 0.6, wet=0.6, brightness=2000)[:samples(dur)]
    rev = wet[::-1]
    rev *= env_points(dur, [(0, 0), (dur - 0.08, 1), (dur, 0)])
    return saturate(rev * 1.3, 1.3)


def yang_swell(rng, v):
    """Yang: a warm swell, a bright major chord blooming like sunlight."""
    p = vary(rng, 0.03)
    dur = 1.9
    shape = env_points(dur, [(0, 0), (0.55, 1), (1.1, 0.8), (dur, 0)])
    chord = 0
    for f, a in ((110, 1.0), (164.8, 0.7), (220, 0.6), (277.2, 0.45), (329.6, 0.35), (440, 0.2)):
        for d in (-0.004, 0.004):
            chord = chord + a * saw(np.full(samples(dur), f * p * (1 + d)), harmonics=8)
    chord = lowpass(chord, 1600)
    glow = bandpass(pink(dur, rng), 1500, 5000) * 0.1
    x = (chord * 0.18 + glow) * shape
    return reverb(x, rng, 1.4, 0.4, wet=0.3, brightness=5000)


def medical_chime(rng, v):
    """Medical ninjutsu: a soft, clear healing chime with a gentle halo."""
    p = vary(rng, 0.04)
    dur = 1.6
    f = 1046 * p
    bell = fm(f, 3.5, 1.2, dur, env_ad(dur, 0.002, 0.2)) * env_ad(dur, 0.006, 0.45)
    halo = sine(f * 2.001, dur) * env_ad(dur, 0.05, 0.4) * 0.2 + sine(f * 0.5, dur) * env_ad(dur, 0.1, 0.5) * 0.25
    return reverb(mix((bell, 0.7), (halo, 1.0)), rng, 1.5, 0.5, wet=0.35, brightness=7000)


# ------------------------------------------------------------------ big moments

def big_impact(rng, v):
    """An S-rank impact: a colossal, ground-shaking boom with a long sub tail."""
    p = vary(rng, 0.05)
    dur = 3.6
    sub = thump(55 * p, 22 * p, 3.0, 0.9)
    punch = thump(140 * p, 50 * p, 0.3, 0.07)
    n = samples(dur)
    blast = sweep_filter(white(dur, rng) * 0.4 + brown(dur, rng) * 0.6, np.geomspace(3500, 120, n), q=0.6)
    blast *= env_ad(dur, 0.002, 0.45)
    debris = grains(dur, rng, 25, lambda r: crack(r, 0.06, 150, 2500, r.uniform(0.005, 0.015)) * r.uniform(0.1, 0.5),
                    density_env=lambda u: np.exp(-u * 2.5))
    x = mix((sub, 1.0), (punch, 0.8), (saturate(blast * 2.5, 3), 0.6), (debris, 0.4), (click(rng, 0.012, 400, 5000), 0.6))
    return reverb(saturate(x, 2.4), rng, 2.5, 0.8, wet=0.28, brightness=1800)


def big_genjutsu(rng, v):
    """Genjutsu: a warped, wavering tone; the world bending out of tune."""
    p = vary(rng, 0.04)
    dur = 2.6
    t = t_axis(dur)
    bend = 1 + 0.05 * np.sin(2 * np.pi * 0.7 * t) + 0.02 * smooth_random(dur, rng, 3)
    a = sine(330 * p * bend)
    b = sine(331.8 * p / bend * 1.5)
    ring = a * sine(glide(57 * p, 41 * p, dur))
    swell = env_points(dur, [(0, 0), (0.7, 1), (1.8, 0.85), (dur, 0)])
    x = (a * 0.4 + b * 0.3 + ring * 0.35) * swell
    rev_tail = reverb(x, rng, 1.8, 0.7, wet=0.5, brightness=3000)[:len(x)][::-1] * env_swell(dur, 0.7, 2.0, 0.6) * 0.5
    return reverb(mix((x, 1.0), (rev_tail, 1.0)), rng, 1.5, 0.5, wet=0.3, brightness=4000)


def big_cloak(rng, v):
    """A chakra cloak or Susanoo forming: a rising, roaring surge that bursts into being."""
    p = vary(rng, 0.05)
    dur = 2.3
    n = samples(dur)
    rise_t = 1.3
    f = np.concatenate([glide(45 * p, 110 * p, rise_t), np.full(n - samples(rise_t), 110 * p)])
    growl = saw(f, harmonics=30) * (0.7 + 0.3 * np.abs(smooth_random(dur, rng, 25)))
    growl = lowpass(saturate(growl * 0.8, 2.5), 1800)
    surge = sweep_filter(pink(dur, rng), np.concatenate([np.geomspace(200, 2500, samples(rise_t)),
                                                         np.geomspace(2500, 400, n - samples(rise_t))]), q=1.0)
    shape = np.concatenate([np.linspace(0, 1, samples(rise_t)) ** 2, np.exp(-np.arange(n - samples(rise_t)) / (0.35 * SR))])
    burst = np.zeros(n)
    place(burst, thump(90 * p, 35 * p, 0.8, 0.2), samples(rise_t), 1.0)
    x = mix((growl * shape, 0.5), (surge * shape, 0.6), (burst, 0.9))
    return reverb(saturate(x, 2.0), rng, 1.6, 0.45, wet=0.25, brightness=3500)


def big_sharingan(rng, v):
    """The Sharingan opening: a sharp, piercing metallic ring with a quick 'shing'."""
    p = vary(rng, 0.03)
    dur = 1.4
    f = 2350 * p
    ring = modal([f, f * 1.51, f * 2.07, f * 2.93], [0.5, 0.35, 0.22, 0.12], [1, 0.6, 0.4, 0.2], dur, rng)
    shing = sweep_filter(white(0.25, rng), np.geomspace(3000, 9000, samples(0.25)), q=4) * env_ad(0.25, 0.005, 0.05)
    low = sine(f / 8, dur) * env_ad(dur, 0.002, 0.3) * 0.3
    return reverb(mix((ring, 0.45), (shing, 0.5), (low, 1.0), (click(rng, 0.004, 4000, 14000), 0.5)),
                  rng, 1.2, 0.35, wet=0.25, brightness=9000)


# ------------------------------------------------------------------ the eyes (docs/WAVE_MANGEKYO.md)

def _heart(rng, p=1.0):
    """One heartbeat, felt more than heard: lub, dub."""
    x = np.zeros(samples(0.6))
    place(x, thump(78 * p, 38 * p, 0.25, 0.06), 0, 1.0)
    place(x, thump(66 * p, 34 * p, 0.25, 0.05), samples(0.19), 0.7)
    return saturate(x, 1.6)


def _choir(freqs, dur, rng, wobble=0.006):
    """Voices far away: detuned saws through a vowel's formants."""
    x = 0
    for f in freqs:
        for d in (-0.005, 0.0, 0.006):
            bend = 1 + d + wobble * smooth_random(dur, rng, 4)
            x = x + saw(np.full(samples(dur), f) * bend, harmonics=24)
    return bandpass(x, 380, 900, order=1) + 0.4 * bandpass(x, 1000, 1500, order=1)


def eye_open(rng, v):
    """The Sharingan opening in a fight: the tomoe spin into place, tick by tick, and lock."""
    p = vary(rng, 0.03)
    dur = 0.75
    x = np.zeros(samples(dur))
    t, gap = 0.0, 0.012
    while t < 0.3:
        place(x, modal([1900 * p, 3150 * p], [0.02, 0.012], [1, 0.6], 0.06, rng) * 0.35, samples(t), 1.0)
        t += gap
        gap *= 1.22
    lock = modal([1180 * p, 1790 * p, 2660 * p], [0.22, 0.14, 0.08], [1, 0.6, 0.35], 0.45, rng)
    place(x, lock, samples(0.3), 0.6)
    place(x, thump(95 * p, 46 * p, 0.3, 0.07), samples(0.3), 0.7)
    air = whoosh(rng, 0.32, 900, 5200, peak_at=0.85, q=2.5)
    place(x, air, 0, 0.55)
    return reverb(x, rng, 0.9, 0.25, wet=0.22, brightness=6000)


def eye_close(rng, v):
    """The eyes going out: the lock undone, the ring falling."""
    p = vary(rng, 0.03)
    dur = 0.5
    f = glide(1180 * p, 520 * p, dur)
    x = sine(f) * env_ad(dur, 0.003, 0.09) * 0.4 + whoosh(rng, dur, 400, 2400, peak_at=0.2, q=2) * 0.5
    return reverb(x, rng, 0.7, 0.2, wet=0.2, brightness=3500)


def eye_mangekyo(rng, v):
    """The Mangekyō: a heartbeat, the breath sucked out of the world, and a cracked bell."""
    p = vary(rng, 0.02)
    dur = 2.4
    x = np.zeros(samples(dur))
    place(x, _heart(rng, p), 0, 1.0)
    suck = (bandpass(pink(0.6, rng), 300, 4000) + 0.5 * _choir([110 * p, 116.5 * p, 164.8 * p], 0.6, rng)) * env_points(0.6, [(0, 0), (0.55, 1), (0.6, 0)])
    place(x, suck, samples(0.12), 0.55)
    bell = modal([311 * p, 329 * p, 466 * p, 698 * p, 1109 * p], [1.1, 0.9, 0.6, 0.35, 0.2], [1, 0.8, 0.5, 0.35, 0.2], 1.7, rng)
    place(x, bell, samples(0.7), 0.6)
    place(x, thump(70 * p, 28 * p, 0.9, 0.25), samples(0.7), 1.0)
    return reverb(saturate(x, 1.5), rng, 1.8, 0.6, wet=0.32, brightness=3000)


def eye_black_fire(rng, v):
    """Amaterasu catching: air dragged in, a dull whump, a flame with no crackle in it."""
    p = vary(rng, 0.05)
    dur = 1.9
    x = np.zeros(samples(dur))
    drag = bandpass(pink(0.35, rng), 150, 1800) * env_points(0.35, [(0, 0), (0.32, 1), (0.35, 0)])
    place(x, drag, 0, 0.3)
    place(x, thump(110 * p, 30 * p, 0.7, 0.16), samples(0.33), 1.0)
    n = samples(1.5)
    burn = lowpass(brown(1.5, rng), 700) * (0.6 + 0.4 * np.abs(smooth_random(1.5, rng, 14))) * env_ad(1.5, 0.03, 0.45)
    hiss = sweep_filter(white(1.5, rng), np.geomspace(2600, 500, n), q=1.2) * env_ad(1.5, 0.01, 0.22)
    place(x, burn * 2.6 + hiss * 0.4, samples(0.34), 1.0)
    return reverb(saturate(x, 2.0), rng, 1.0, 0.3, wet=0.2, brightness=1800)


def eye_clock(rng, v):
    """Tokoyo: a great clock ticks, ticks, and stops."""
    p = vary(rng, 0.02)
    dur = 2.0
    x = np.zeros(samples(dur))

    def tick(r, f):
        return modal([f, f * 2.3, f * 3.7], [0.05, 0.03, 0.015], [1, 0.6, 0.4], 0.2, r) + pad_to(click(r, 0.006, 1200, 7000), 0.2) * 0.8

    place(x, tick(rng, 640 * p), 0, 0.7)
    place(x, tick(rng, 520 * p), samples(0.24), 0.75)
    place(x, tick(rng, 640 * p), samples(0.52), 0.85)
    toll = modal([98 * p, 196.6 * p, 233 * p, 294 * p, 415 * p], [0.9, 0.7, 0.5, 0.35, 0.25], [1, 0.8, 0.5, 0.4, 0.3], 1.3, rng)
    place(x, toll, samples(0.7), 0.9)
    place(x, thump(80 * p, 36 * p, 0.5, 0.12), samples(0.7), 0.8)
    return reverb(x, rng, 1.8, 0.55, wet=0.3, brightness=3500)


def eye_cord(rng, v):
    """Yasakani: a string drawn tight, beads knocking along it."""
    p = vary(rng, 0.04)
    dur = 1.3
    f = glide(92 * p, 148 * p, 0.25)
    pull = saw(np.concatenate([f, np.full(samples(dur) - len(f), 148 * p)]), harmonics=18) * env_ad(dur, 0.01, 0.35)
    x = lowpass(pull, 2200) * 0.5
    for i in range(7):
        place(x, modal([1500 * p * rng.uniform(0.9, 1.15), 2700 * p], [0.03, 0.015], [1, 0.4], 0.1, rng), samples(0.12 + i * 0.07 + rng.uniform(0, 0.02)), 0.35 - i * 0.03)
    return reverb(saturate(x, 1.6), rng, 1.0, 0.3, wet=0.25, brightness=3500)


def eye_gravity(rng, v):
    """Ōhirume: a weight with no bottom; the air bends round it."""
    p = vary(rng, 0.04)
    dur = 2.6
    t = t_axis(dur)
    sub = sine(glide(62 * p, 24 * p, dur)) * (0.8 + 0.2 * np.sin(2 * np.pi * 5 * t))
    grind = lowpass(brown(dur, rng), 420) * (0.5 + 0.5 * np.abs(smooth_random(dur, rng, 9)))
    pull = sweep_filter(pink(dur, rng), np.geomspace(3000, 180, samples(dur)), q=3)
    shape = env_points(dur, [(0, 0), (0.35, 1), (1.6, 0.8), (dur, 0)])
    return reverb(saturate(mix((sub, 1.0), (grind, 0.9), (pull, 0.4)) * shape, 2.0), rng, 1.6, 0.5, wet=0.25, brightness=1500)


# ------------------------------------------------------------------ Susanoo

def _bone(rng, p=1.0):
    """A great bone set in its place: a dry knock with a hollow behind it."""
    return modal([210 * p, 395 * p, 640 * p], [0.05, 0.035, 0.02], [1, 0.7, 0.4], 0.25, rng) + pad_to(crack(rng, 0.03, 200, 2600, 0.006), 0.25) * 0.9


def susanoo_raise(rng, v):
    """Susanoo rising: a roar of chakra, ribs closing one after another, voices under it all."""
    p = vary(rng, 0.03)
    dur = 3.0
    x = np.zeros(samples(dur))
    n = samples(dur)
    roar = sweep_filter(pink(dur, rng) * 0.6 + brown(dur, rng), np.concatenate([np.geomspace(160, 1500, n // 3), np.geomspace(1500, 260, n - n // 3)]), q=0.9)
    roar *= env_points(dur, [(0, 0), (0.7, 1), (1.4, 0.7), (dur, 0)])
    place(x, saturate(roar * 2, 2), 0, 0.7)
    for i in range(8):
        place(x, _bone(rng, p * (0.8 + i * 0.05)), samples(0.25 + i * 0.13), 0.55 + 0.05 * i)
    place(x, _choir([73.4 * p, 110 * p, 146.8 * p, 174.6 * p], 2.4, rng) * env_points(2.4, [(0, 0), (1.0, 1), (2.4, 0)]), samples(0.4), 0.4)
    place(x, thump(64 * p, 26 * p, 1.2, 0.35), samples(1.25), 1.1)
    return reverb(saturate(x, 1.7), rng, 2.0, 0.6, wet=0.28, brightness=2600)


def susanoo_grow(rng, v):
    """A stage closing over the last: muscle drawn tight, plates locking."""
    p = vary(rng, 0.04)
    dur = 1.8
    x = np.zeros(samples(dur))
    stretch = lowpass(saw(glide(48 * p, 96 * p, 0.8), harmonics=26) * (0.6 + 0.4 * np.abs(smooth_random(0.8, rng, 30))), 1100) * env_points(0.8, [(0, 0), (0.7, 1), (0.8, 0)])
    place(x, stretch, 0, 0.5)
    for i in range(5):
        plate = modal([330 * p * (1 + 0.1 * i), 905 * p, 1480 * p], [0.16, 0.09, 0.05], [1, 0.6, 0.35], 0.4, rng)
        place(x, plate, samples(0.6 + i * 0.09), 0.35)
    place(x, thump(72 * p, 28 * p, 0.9, 0.25), samples(0.8), 1.0)
    return reverb(saturate(x, 1.8), rng, 1.5, 0.45, wet=0.25, brightness=3200)


def susanoo_swing(rng, v):
    """An arm as long as a house going past."""
    p = vary(rng, 0.08)
    dur = 0.85
    x = whoosh(rng, dur, 70 * p, 620 * p, peak_at=0.5, q=1.1, body=2.2) * 1.3
    x = x + whoosh(rng, dur, 600 * p, 2600 * p, peak_at=0.55, q=2.2) * 0.35
    return reverb(saturate(x * 1.5, 2.0), rng, 0.8, 0.25, wet=0.18, brightness=2500)


def susanoo_hit(rng, v):
    """A blow stopped by it: a deep glassy knock, the chakra ringing."""
    p = vary(rng, 0.07)
    dur = 0.9
    ring = modal([262 * p, 415 * p, 783 * p, 1244 * p], [0.28, 0.18, 0.1, 0.05], [1, 0.7, 0.5, 0.25], dur, rng)
    x = mix((ring, 0.6), (thump(130 * p, 48 * p, 0.4, 0.07), 0.9), (click(rng, 0.008, 700, 6000), 0.5))
    return reverb(saturate(x, 1.5), rng, 0.9, 0.3, wet=0.2, brightness=4500)


def susanoo_break(rng, v):
    """It shatters: a crack that runs, then sheets of chakra falling like glass."""
    p = vary(rng, 0.05)
    dur = 2.2
    x = np.zeros(samples(dur))
    for i in range(6):
        place(x, crack(rng, 0.05, 250, 5200, 0.009), samples(0.03 * i + rng.uniform(0, 0.012)), 0.9)
    place(x, thump(120 * p, 32 * p, 0.8, 0.18), samples(0.17), 1.0)

    def shard(r):
        f = r.uniform(900, 3600)
        return modal([f, f * 1.53, f * 2.41], [0.09, 0.05, 0.03], [1, 0.5, 0.3], 0.25, r) * r.uniform(0.15, 0.6)

    fall = grains(1.7, rng, 42, shard, density_env=lambda u: np.exp(-u * 2.6))
    place(x, fall, samples(0.18), 0.5)
    place(x, sweep_filter(white(0.8, rng), np.geomspace(6000, 500, samples(0.8)), q=0.8) * env_ad(0.8, 0.002, 0.14), samples(0.17), 0.5)
    return reverb(saturate(x, 1.6), rng, 1.6, 0.5, wet=0.28, brightness=5000)


def susanoo_clash(rng, v):
    """Two of them, weapon on weapon: a bell the size of a gate, and the ground under it."""
    p = vary(rng, 0.04)
    dur = 2.6
    bell = modal([147 * p, 233 * p, 349 * p, 622 * p, 987 * p, 1661 * p], [1.0, 0.8, 0.5, 0.3, 0.18, 0.09], [1, 0.9, 0.7, 0.5, 0.35, 0.25], dur, rng)
    edge = sweep_filter(white(0.5, rng), np.geomspace(7000, 1800, samples(0.5)), q=2) * env_ad(0.5, 0.001, 0.09)
    x = mix((bell, 0.6), (edge, 0.45), (thump(96 * p, 26 * p, 1.4, 0.3), 1.0), (click(rng, 0.01, 900, 9000), 0.7))
    return reverb(saturate(x, 1.9), rng, 2.0, 0.6, wet=0.26, brightness=4200)


# ------------------------------------------------------------------ UI (quiet, minimal, ink and paper)

def ui_open(rng, v):
    """A screen opening: a soft paper slide rising, with a faint low tone."""
    dur = 0.28
    paper = sweep_filter(white(dur, rng), np.geomspace(700, 3500, samples(dur)), q=1.4) * env_points(dur, [(0, 0), (0.12, 1), (dur, 0)])
    tone = sine(glide(392, 523, dur)) * env_ad(dur, 0.02, 0.07) * 0.25
    return mix((paper, 0.5), (tone, 1.0))


def ui_close(rng, v):
    """A screen closing: the same slide, falling and a little shorter."""
    dur = 0.22
    paper = sweep_filter(white(dur, rng), np.geomspace(3000, 600, samples(dur)), q=1.4) * env_points(dur, [(0, 0), (0.05, 1), (dur, 0)])
    tone = sine(glide(440, 330, dur)) * env_ad(dur, 0.01, 0.05) * 0.2
    return mix((paper, 0.5), (tone, 1.0))


def ui_hover(rng, v):
    """Hovering a button: the tiniest wooden tick."""
    p = vary(rng, 0.05)
    dur = 0.05
    tick = modal([2400 * p, 4100 * p], [0.008, 0.004], [1, 0.4], dur, rng)
    return mix((tick, 0.6), (click(rng, 0.003, 3000, 9000), 0.15))


def ui_click(rng, v):
    """A button press: a small, firm wooden knock."""
    p = vary(rng, 0.04)
    dur = 0.1
    knock = modal([1180 * p, 2900 * p, 4600 * p], [0.02, 0.01, 0.005], [1, 0.5, 0.25], dur, rng)
    return mix((knock, 0.8), (click(rng, 0.004, 2000, 9000), 0.35), (thump(240, 160, 0.04, 0.008), 0.3))


def talk_murmur(rng, v):
    """One syllable of nobody's language: a soft voice through two formants, half swallowed."""
    d = [0.085, 0.10, 0.075, 0.11, 0.09, 0.08, 0.105, 0.07][v % 8]
    f1, f2 = [(430, 1050), (560, 1250), (330, 1500), (620, 1080), (400, 880), (500, 1650), (360, 760), (540, 1400)][v % 8]
    f0 = 168 * vary(rng, 0.05)
    x = saw(glide(f0 * 1.06, f0 * rng.uniform(0.86, 1.04), d), harmonics=22)
    a = bandpass(x, f1 * 0.72, f1 * 1.35) + 0.45 * bandpass(x, f2 * 0.8, f2 * 1.22) + 0.25 * lowpass(x, 260)
    breath = bandpass(white(d, rng), 1800, 5200) * 0.05
    y = (a + breath) * env_points(d, [(0, 0), (0.014, 1), (d * 0.55, 0.75), (d, 0)])
    return lowpass(y, 3200)


def ui_tab(rng, v):
    """Switching tabs: a short, soft slide and tick."""
    dur = 0.13
    slide = bandpass(white(dur, rng), 1500, 5000) * env_points(dur, [(0, 0), (0.04, 1), (dur, 0)])
    tick = modal([1600, 3300], [0.012, 0.006], [1, 0.4], dur, rng)
    return mix((slide, 0.25), (tick, 0.5))


def _taiko(rng, f=70):
    dur = 0.9
    return mix((thump(f * 1.6, f, dur, 0.18), 1.0), (lowpass(white(0.08, rng), 1200) * env_ad(0.08, 0.001, 0.015), 0.4))


def ui_rank_up(rng, v):
    """A rank-up / advancement sting: two taiko hits and a rising chord crowned by a bell."""
    dur = 2.8
    x = np.zeros(samples(dur))
    place(x, _taiko(rng, 65), 0, 0.9)
    place(x, _taiko(rng, 82), samples(0.22), 1.0)
    notes = [(220, 0.42), (277.2, 0.52), (329.6, 0.62), (440, 0.72)]
    for f, at in notes:
        tone = (saw(np.full(samples(1.8), f), harmonics=6) * 0.5 + sine(f, 1.8)) * env_ad(1.8, 0.01, 0.6)
        place(x, lowpass(tone, 2200), samples(at), 0.22)
    bell = fm(880, 3.5, 1.5, 1.8, env_ad(1.8, 0.002, 0.2)) * env_ad(1.8, 0.003, 0.6)
    place(x, bell, samples(0.72), 0.35)
    return reverb(x, rng, 1.6, 0.5, wet=0.25, brightness=6000)


def ui_mission_complete(rng, v):
    """A mission complete: one taiko, then a calm two-note resolution and a soft chime."""
    dur = 2.4
    x = np.zeros(samples(dur))
    place(x, _taiko(rng, 72), 0, 0.85)
    for f, at in ((293.7, 0.18), (392, 0.45)):
        tone = (sine(f, 1.6) + 0.4 * sine(f * 2, 1.6) + 0.2 * sine(f * 1.5, 1.6)) * env_ad(1.6, 0.01, 0.5)
        place(x, tone, samples(at), 0.3)
    bell = fm(1174.7, 3.5, 1.0, 1.6, env_ad(1.6, 0.002, 0.2)) * env_ad(1.6, 0.003, 0.5)
    place(x, bell, samples(0.6), 0.25)
    return reverb(x, rng, 1.6, 0.5, wet=0.28, brightness=6000)


# ------------------------------------------------------------------ the character creator: paper, wood, a brush, and quiet music

def _koto(f, seconds, bright=1.0, where=0.13, press=0.0, long=1.0):
    """A silk string over a wooden board, plucked at {where} of its length. {press}: pushed up by that many half notes after the pluck and let go."""
    t = t_axis(seconds)
    bend = 2 ** (press / 12 * np.exp(-((t - 0.34) / 0.16) ** 2)) if press else np.ones_like(t)
    turn = 2 * np.pi * np.cumsum(f * bend) / SR
    x = np.zeros_like(t)
    for k in range(1, 26):
        h = f * k * np.sqrt(1 + 0.00012 * k * k)
        if h > 9000:
            break
        amp = abs(np.sin(np.pi * k * where)) / k ** (1.25 - 0.3 * bright)
        tau = long * 2.3 * (220 / f) ** 0.45 / (1 + 0.16 * k ** 1.25)
        x += amp * np.sin(turn * (h / f)) * np.exp(-t / tau)
    x *= 1 - np.exp(-t / 0.0012)
    return x * tail_taper(len(t), 0.2)


def _nail(rng, much):
    """The ivory nail leaving the string, and the board answering."""
    x = np.zeros(samples(0.12))
    place(x, bandpass(white(0.012, rng) * env_ad(0.012, 0.0003, 0.002), 1800, 7000), 0, much)
    place(x, modal([196, 318, 455], [0.05, 0.035, 0.02], [1, 0.6, 0.35], 0.12, rng, 0.02), 0, much * 0.8)
    return x


def creator_music(rng, v):
    """The room you make yourself in (a seamless 64 s loop): a koto that thinks between its phrases, one long breath of a bamboo flute, a bowl, evening air."""
    dur = 64.0
    note = lambda name, up=0: {"D": 146.83, "Eb": 155.56, "G": 196.0, "A": 220.0, "Bb": 233.08}[name] * 2 ** up
    x = np.zeros(samples(dur))
    # (second, note, octave, loud, pressed): the old "in" scale, D Eb G A Bb
    tune = [
        (0.0, "D", 0, .85, 0), (0.0, "A", 0, .45, 0), (1.5, "A", 1, .8, 0), (2.25, "Bb", 1, .62, 0), (3.0, "A", 1, .7, 0), (4.5, "G", 1, .72, 0), (6.0, "Eb", 1, .8, 1), (7.5, "D", 1, .72, 0),
        (10.5, "G", 0, .5, 0), (10.62, "D", 1, .5, 0), (10.74, "G", 1, .6, 0), (12.0, "A", 1, .8, 0), (13.5, "D", 2, .82, 0), (14.25, "Bb", 1, .6, 0), (15.0, "A", 1, .74, 1), (17.25, "G", 1, .55, 0), (18.0, "Eb", 1, .6, 0),
        (18.75, "D", 1, .7, 0), (21.0, "A", 0, .5, 0), (21.12, "Eb", 1, .5, 0), (22.5, "D", 1, .6, 0),
        (28.5, "D", 2, .75, 0), (29.25, "Eb", 2, .7, 0), (30.0, "D", 2, .7, 0), (30.75, "Bb", 1, .6, 0), (31.5, "A", 1, .74, 0), (33.0, "G", 1, .7, 2), (34.5, "A", 1, .62, 0), (36.0, "D", 1, .74, 0),
        (39.0, "Bb", 0, .5, 0), (39.12, "D", 1, .5, 0), (39.24, "G", 1, .55, 0), (39.36, "Bb", 1, .62, 0), (41.25, "A", 1, .74, 1), (42.75, "G", 1, .6, 0), (43.5, "Eb", 1, .6, 0), (45.0, "D", 1, .76, 0),
        (52.5, "A", 0, .5, 0), (53.25, "Bb", 0, .5, 0), (54.0, "D", 1, .6, 0), (55.5, "Eb", 1, .62, 1), (57.0, "D", 1, .66, 0), (58.5, "A", 0, .55, 0), (60.75, "G", 0, .46, 0), (61.5, "Eb", 0, .5, 0),
    ]
    for at, name, up, loud, press in tune:
        at += rng.uniform(-0.02, 0.025)
        place(x, _koto(note(name, up), 5.0, 0.35 + 0.5 * loud, 0.12 + 0.03 * rng.random(), press), samples(max(0, at)), loud * 0.62, wrap=True)
        place(x, _nail(rng, 0.05 + 0.07 * loud), samples(max(0, at)), 1.0, wrap=True)
    for at, name in ((0.0, "D"), (9.0, "G"), (16.5, "A"), (24.0, "D"), (33.0, "G"), (37.5, "D"), (48.0, "D"), (57.0, "A")):  # the lowest strings
        place(x, _koto(note(name, -1), 7.5, 0.1, 0.2, 0, 1.2), samples(at), 0.62, wrap=True)
    # the flute: long notes that begin a little low, tremble late and lose themselves in breath
    flute = np.zeros_like(x)
    for at, long, name, up in ((23.2, 5.0, "A", 1), (28.6, 2.6, "G", 1), (31.4, 5.6, "D", 1), (46.0, 4.6, "D", 2), (50.4, 2.4, "Bb", 1), (52.9, 6.4, "A", 1)):
        t = t_axis(long)
        shake = np.clip((t - 1.0) / 1.6, 0, 1) * 0.011 * np.sin(2 * np.pi * 4.7 * t + 0.6 * np.sin(2 * np.pi * 0.5 * t))
        f = note(name, up) * (1 - 0.035 * np.exp(-t / 0.10)) * (1 + shake)
        env = env_points(long, [(0, 0), (0.22, 0.75), (0.45 * long, 1), (0.8 * long, 0.6), (long, 0)])
        turn = 2 * np.pi * np.cumsum(f) / SR
        voice = np.sin(turn) + 0.30 * np.sin(2 * turn) + 0.10 * np.sin(3 * turn)
        breath = bandpass(white(long, rng), note(name, up) * 0.9, note(name, up) * 3.4) * (0.4 + 0.6 * np.exp(-t / 0.18))
        place(flute, (voice + 0.55 * breath) * env, samples(at), 1.0, wrap=True)
    for at, f in ((8.4, 587.3), (26.2, 440.0), (46.6, 293.7), (62.4, 392.0)):
        place(x, _bowl(f, 7.0, rng, 0.03, 1.5), samples(at), 0.10, wrap=True)
    air = bandpass(pink(dur, rng, circular=True), 220, 1500, circular=True) * (0.5 + 0.5 * smooth_random(dur, rng, 0.12, circular=True))
    leaves = bandpass(white(dur, rng), 2600, 7000, circular=True) * np.clip(smooth_random(dur, rng, 0.2, circular=True), 0, 1) ** 2
    dry = lowpass(x, 5200, order=1, circular=True) + 0.105 * flute
    wet = reverb(dry, rng, 4.2, 1.3, wet=0.40, brightness=2600, circular=True)
    return loopify(norm(wet, 0) + 0.020 * norm(air, 0) + 0.010 * norm(leaves, 0))


def creator_brush(rng, v):
    """A dry brush on thick paper, one short stroke."""
    d = [0.20, 0.26, 0.17, 0.30][v % 4]
    hiss = bandpass(white(d, rng), 1700, 6800) * (0.55 + 0.45 * np.abs(smooth_random(d, rng, 60)))
    under = bandpass(pink(d, rng), 280, 1200)
    x = (hiss * 0.55 + under * 0.7) * env_points(d, [(0, 0), (0.02, 1), (0.45 * d, 0.5), (0.72 * d, 0.85), (d, 0)])
    return reverb(x, rng, 0.35, 0.10, wet=0.10, brightness=5000)


def creator_page(rng, v):
    """A sheet of heavy paper lifted and laid down."""
    d = [0.42, 0.48, 0.38][v % 3]
    lift = sweep_filter(white(d, rng), np.geomspace(900, 4200, samples(d)), q=1.1) * env_points(d, [(0, 0), (0.10, 0.9), (0.24, 0.35), (d * 0.8, 0.55), (d, 0)])
    x = np.zeros(samples(d + 0.15))
    place(x, lift, 0, 0.7)
    for i in range(7):
        place(x, crack(rng, 0.012, 1500, 7000, 0.003), samples(rng.uniform(0.01, d * 0.8)), rng.uniform(0.06, 0.2))
    place(x, bandpass(white(0.05, rng) * env_ad(0.05, 0.001, 0.012), 200, 1800), samples(d * 0.86), 0.8)
    return reverb(x, rng, 0.4, 0.12, wet=0.12, brightness=4500)


def creator_tick(rng, v):
    """A little wooden peg clicking past a leaf spring: the scroll runs."""
    p = [1.0, 1.06, 0.95, 1.02][v % 4]
    x = _wood(rng, 720 * p, 0.7, 0.07)
    place(x, click(rng, 0.004, 2500, 9000), 0, 0.5)
    return x


def creator_stamp(rng, v):
    """A stone seal pressed into red paste and onto paper: a knock, the desk, a small sticky lift."""
    p = vary(rng, 0.03)
    x = np.zeros(samples(0.6))
    place(x, thump(170 * p, 58 * p, 0.25, 0.05), 0, 1.3)
    place(x, _wood(rng, 205 * p, 0.9, 0.2), samples(0.002), 0.8)
    place(x, bandpass(white(0.06, rng) * env_ad(0.06, 0.001, 0.014), 300, 2600), 0, 0.7)
    place(x, bandpass(white(0.09, rng), 900, 4200) * env_swell(0.09, 0.07, 2), samples(0.23), 0.16)
    return reverb(x, rng, 0.8, 0.22, wet=0.16, brightness=3200)


def creator_common(rng, v):
    """The scroll stops on something ordinary: wood, and one low string."""
    x = np.zeros(samples(1.5))
    place(x, _wood(rng, 300, 0.8, 0.16), 0, 0.8)
    place(x, _koto((146.83, 110.0)[v % 2], 1.4, 0.4), samples(0.01), 0.6)
    return reverb(x, rng, 1.0, 0.3, wet=0.2, brightness=3000)


def creator_rare(rng, v):
    """Something rare: the string leaps an octave and a bowl answers."""
    x = np.zeros(samples(3.4))
    place(x, _wood(rng, 260, 0.9, 0.18), 0, 0.8)
    for i, f in enumerate(((146.83, 220.0, 293.66, 440.0), (146.83, 196.0, 293.66, 392.0))[v % 2]):
        place(x, _koto(f, 2.6, 0.7), samples(0.02 + 0.075 * i), 0.55)
    place(x, _bowl(587.3, 3.0, rng, 0.04, 1.0), samples(0.30), 0.42)
    return reverb(x, rng, 1.8, 0.6, wet=0.28, brightness=4200)


def creator_epic(rng, v):
    """Something people tell each other about: a drum, the run up the strings, two bowls."""
    x = np.zeros(samples(4.6))
    place(x, _skin(rng, 74, 1.6, 0.5), 0, 0.75)
    for i, f in enumerate(((146.83, 196.0, 220.0, 293.66, 392.0, 440.0, 587.33), (146.83, 220.0, 196.0, 293.66, 440.0, 392.0, 587.33))[v % 2]):
        place(x, _koto(f, 2.6, 0.8), samples(0.06 + 0.06 * i), 0.42)
    place(x, _bowl(440.0, 4.0, rng, 0.04, 1.3), samples(0.46), 0.5)
    place(x, _bowl(880.0, 3.0, rng, 0.02, 1.0), samples(0.62), 0.2)
    return reverb(x, rng, 2.4, 0.8, wet=0.32, brightness=4400)


def creator_legend(rng, v):
    """Once in a hundred lives: the great bell, far off, and everything the strings have."""
    x = np.zeros(samples(8.0))
    place(x, _skin(rng, 58, 2.2, 0.7), 0, 0.9)
    place(x, _temple_bell(rng, 7.5, (110.0, 98.0)[v % 2], 0.7), samples(0.02), 0.5)
    for i, f in enumerate((146.83, 155.56, 196.0, 220.0, 293.66, 311.13, 392.0, 440.0, 587.33, 880.0)):
        place(x, _koto(f, 3.0, 0.9), samples(0.28 + 0.055 * i), 0.34)
    for i, f in enumerate((587.33, 880.0, 1174.7)):
        place(x, _bowl(f, 4.5, rng, 0.0, 1.4), samples(0.9 + 0.12 * i), 0.26 - 0.06 * i)
    return reverb(saturate(x * 0.8, 1.2), rng, 3.0, 1.0, wet=0.34, brightness=4000)


def creator_card(rng, v):
    """A stiff card thrown through the air, turning."""
    d = 1.1
    t = t_axis(d)
    spin = 0.35 + 0.65 * np.abs(np.sin(2 * np.pi * (7.5 * t - 2.2 * t * t))) ** 1.6
    air = sweep_filter(white(d, rng), np.geomspace(500, 2600, samples(d)), q=1.2) * spin * env_points(d, [(0, 0), (0.15, 0.6), (0.7, 1), (d, 0)])
    return reverb(air, rng, 0.6, 0.18, wet=0.14, brightness=4200)


def creator_snip(rng, v):
    """Scissors through hair: two blades sliding on each other, the hair giving way, the snap."""
    p = vary(rng, 0.05)
    x = np.zeros(samples(0.34))
    slide = bandpass(white(0.13, rng), 3000, 10500) * env_swell(0.13, 0.12, 1.6)
    place(x, slide, 0, 0.5)
    for i in range(8):
        place(x, crack(rng, 0.008, 1200, 5200, 0.002), samples(0.02 + 0.013 * i + rng.uniform(0, 0.006)), 0.18)
    place(x, _plate(rng, 2350 * p, 0.16, 0.5), samples(0.128), 0.55)
    place(x, click(rng, 0.005, 2000, 10000), samples(0.128), 0.8)
    return reverb(x, rng, 0.3, 0.08, wet=0.08, brightness=6500)


def creator_wake(rng, v):
    """You open your eyes: a breath in, one warm string, the world getting its sounds back."""
    d = 5.0
    x = np.zeros(samples(d))
    breath = sweep_filter(pink(1.5, rng), np.geomspace(500, 2100, samples(1.5)), q=1.4) * env_swell(1.5, 1.2, 1.8, 0.2)
    place(x, breath, 0, 0.8)
    for i, f in enumerate(((73.42, 146.83, 220.0, 293.66), (73.42, 146.83, 196.0, 293.66))[v % 2]):
        place(x, _koto(f, 4.0, 0.5, long=1.3), samples(1.35 + 0.05 * i), 0.5)
    place(x, _bowl(293.66, 3.5, rng, 0.0, 1.5), samples(1.4), 0.35)
    leaves = bandpass(white(3.4, rng), 1800, 6500) * env_points(3.4, [(0, 0), (1.4, 0.5), (3.4, 0)]) * (0.6 + 0.4 * smooth_random(3.4, rng, 3))
    place(x, leaves, samples(1.5), 0.10)
    return reverb(x, rng, 2.2, 0.7, wet=0.28, brightness=3600)


# ------------------------------------------------------------------ ambience (seamless loops)

def _bird(rng):
    """A distant little bird: two or three quick pitch-swept chirps."""
    out = np.zeros(samples(0.5))
    at = 0.0
    base = rng.uniform(2800, 4200)
    for _ in range(rng.integers(2, 4)):
        d = rng.uniform(0.04, 0.08)
        f = glide(base * rng.uniform(0.9, 1.1), base * rng.uniform(1.2, 1.5), d)
        place(out, sine(f * (1 + 0.03 * np.sin(2 * np.pi * 60 * t_axis(d)))) * env_ad(d, 0.005, d / 3), samples(at))
        at += d + rng.uniform(0.03, 0.08)
    return out


def _knock(rng):
    """A far-off hammer on wood."""
    f = rng.uniform(300, 520)
    return modal([f, f * 2.3, f * 3.9], [0.05, 0.025, 0.012], [1, 0.5, 0.25], 0.25, rng)


def _wind_chime(rng):
    f = rng.choice([1318.5, 1568, 1760, 2093])
    return fm(f, 2.76, 0.8, 1.5, env_ad(1.5, 0.002, 0.2)) * env_ad(1.5, 0.002, 0.5)


def ambient_village(rng, v):
    """A village on a calm day (a 24 s loop): soft wind, leaves, distant birds, a hammer, a chime."""
    dur = 24.0
    t = t_axis(dur)
    wind_env = 0.55 + 0.45 * (0.5 + 0.5 * np.sin(2 * np.pi * (3 / dur) * t + rng.uniform(0, 6)))
    wind = bandpass(pink(dur, rng, circular=True), 180, 900, circular=True) * wind_env
    leaves = bandpass(white(dur, rng), 2500, 7000, circular=True) * wind_env ** 3 * 0.12
    x = wind * 0.5 + leaves
    for _ in range(int(rng.integers(5, 8))):
        place(x, lowpass(_bird(rng), 6000), samples(rng.uniform(0, dur)), rng.uniform(0.03, 0.07), wrap=True)
    knock_at = rng.uniform(0, dur)
    for k in range(int(rng.integers(3, 6))):
        place(x, _knock(rng), samples(knock_at + k * rng.uniform(0.45, 0.6)), 0.05, wrap=True)
    for _ in range(3):
        place(x, _wind_chime(rng), samples(rng.uniform(0, dur)), 0.025, wrap=True)
    x = reverb(x, rng, 2.0, 0.6, wet=0.35, brightness=4000, circular=True)
    return loopify(highpass(x, 40, circular=True))


def ambient_sanctuary(rng, v):
    """The sage sanctuary (a 20 s loop): a deep still drone, falling water and stone chimes."""
    dur = 20.0
    t = t_axis(dur)
    drone = 0
    for f, a in ((55, 1.0), (82.5, 0.6), (110, 0.5), (165, 0.25)):
        fq = round(f * dur) / dur
        fb = round((f + 0.25) * dur) / dur
        drone = drone + a * (np.sin(2 * np.pi * fq * t) + 0.6 * np.sin(2 * np.pi * fb * t))
    breath = 0.7 + 0.3 * np.sin(2 * np.pi * (2 / dur) * t)
    water = lowpass(pink(dur, rng, circular=True), 1400, circular=True) * (0.85 + 0.15 * np.sin(2 * np.pi * (5 / dur) * t))
    x = drone * breath * 0.12 + water * 0.18
    for _ in range(4):
        f = rng.choice([392, 523.3, 587.3, 784])
        stone = modal([f, f * 2.76, f * 5.4], [0.9, 0.4, 0.15], [1, 0.3, 0.1], 3.0, rng)
        place(x, stone, samples(rng.uniform(0, dur)), 0.05, wrap=True)
    x = reverb(x, rng, 3.0, 1.0, wet=0.4, brightness=3000, circular=True)
    return loopify(highpass(x, 30, circular=True))


# ------------------------------------------------------------------ space-time and genjutsu (2026-11-18)

def hiraishin_flash(rng, v):
    """The Flying Raijin: no travel, so no whoosh. A crisp 'tsh-ing': a razor transient, a bright
    metallic glint gliding down a little, a tiny air snap and almost no tail. Gone in a blink."""
    p = vary(rng, 0.03)
    dur = 0.55
    n = samples(dur)
    edge = click(rng, 0.003, 5000, 16000)
    snap = sweep_filter(white(0.07, rng), np.geomspace(9000, 2500, samples(0.07)), q=3) * env_ad(0.07, 0.001, 0.012)
    f = 3100 * p
    glint = modal([f, f * 1.47, f * 2.12, f * 3.3], [0.16, 0.11, 0.07, 0.04], [1, 0.55, 0.35, 0.18], dur, rng)
    zip_ = sine(glide(5200 * p, 1900 * p, 0.09)) * env_ad(0.09, 0.001, 0.025)
    body = thump(260 * p, 120 * p, 0.12, 0.025)
    x = np.zeros(n)
    place(x, edge, 0, 0.9)
    place(x, snap, 0, 0.55)
    place(x, zip_, samples(0.002), 0.35)
    place(x, glint, samples(0.004), 0.38)
    place(x, body, 0, 0.5)
    return reverb(x, rng, 0.5, 0.12, wet=0.12, brightness=9000)


def hiraishin_mark(rng, v):
    """A formula mark set down: a dry brush 'tk' on paper and a faint shimmering ring of chakra."""
    p = vary(rng, 0.05)
    dur = 0.7
    tick = bandpass(white(0.03, rng), 1200, 6000) * env_ad(0.03, 0.001, 0.006)
    brush = bandpass(pink(0.12, rng), 2000, 7000) * env_ad(0.12, 0.01, 0.04) * 0.4
    f = 1760 * p
    shimmer = fm(f, 1.5, 0.6, dur, env_ad(dur, 0.002, 0.15)) * env_ad(dur, 0.01, 0.2) * (0.7 + 0.3 * sine(11, dur))
    x = np.zeros(samples(dur))
    place(x, tick, 0, 0.8)
    place(x, brush, 0, 0.6)
    place(x, shimmer, samples(0.02), 0.22)
    return reverb(x, rng, 0.8, 0.25, wet=0.25, brightness=7000)


def flicker_burst(rng, v):
    """The Body Flicker: a short hard snap of displaced air, a cloth flap and a puff, no long whoosh."""
    p = vary(rng, 0.06)
    dur = 0.45
    air = whoosh(rng, 0.16, 500 * p, 5000 * p, peak_at=0.25, q=1.2)
    flap = bandpass(white(0.05, rng), 300, 2500) * env_ad(0.05, 0.002, 0.012)
    puff = lowpass(brown(0.3, rng), 600) * env_ad(0.3, 0.01, 0.08)
    x = np.zeros(samples(dur))
    place(x, click(rng, 0.004, 1500, 9000), 0, 0.5)
    place(x, air, 0, 0.9)
    place(x, flap, samples(0.01), 0.5)
    place(x, puff, samples(0.03), 0.45)
    return reverb(x, rng, 0.4, 0.1, wet=0.1, brightness=6000)


def genjutsu_heartbeat(rng, v):
    """Inside the illusion: a slow, heavy heartbeat heard from inside the skull, a little too low."""
    p = vary(rng, 0.04)
    dur = 1.2
    x = np.zeros(samples(dur))
    for at, g in ((0.0, 1.0), (0.26, 0.65)):
        place(x, thump(62 * p, 34 * p, 0.32, 0.07), samples(at), g)
        place(x, lowpass(brown(0.1, rng), 200) * env_ad(0.1, 0.004, 0.03), samples(at), g * 0.3)
    return reverb(lowpass(x, 500), rng, 0.9, 0.3, wet=0.3, brightness=800)


def genjutsu_whispers(rng, v):
    """Whispers with no words: breathy formant-filtered noise, panning in and out, reversed at the end."""
    dur = 3.2
    t = t_axis(dur)
    x = np.zeros(samples(dur))
    for _ in range(7):
        d = rng.uniform(0.25, 0.7)
        breath = white(d, rng)
        f1 = rng.uniform(700, 1400)
        voice = biquad_bandpass(breath, f1, 6) + 0.6 * biquad_bandpass(breath, f1 * rng.uniform(1.9, 2.6), 8)
        voice *= env_points(d, [(0, 0), (d * 0.3, 1), (d * 0.6, 0.6), (d, 0)])
        voice *= 0.6 + 0.4 * np.abs(smooth_random(d, rng, 18))
        place(x, voice, samples(rng.uniform(0, dur - d)), rng.uniform(0.3, 0.8))
    x *= env_swell(dur, 1.6, 1.5, 0.3)
    tail = reverb(x, rng, 1.6, 0.6, wet=0.6, brightness=3000)[:len(x)][::-1] * 0.35
    return reverb(mix((x, 1.0), (tail, 1.0)), rng, 1.4, 0.5, wet=0.35, brightness=3500)


def genjutsu_crows(rng, v):
    """A flock of crows in the illusion: rough, grainy caws and a storm of wing beats."""
    dur = 2.6
    x = np.zeros(samples(dur))
    for _ in range(int(rng.integers(4, 7))):
        d = rng.uniform(0.18, 0.32)
        f = glide(rng.uniform(520, 700), rng.uniform(380, 480), d)
        caw = saw(f * (1 + 0.04 * sine(28, d)), harmonics=25)
        caw = biquad_bandpass(caw, rng.uniform(1100, 1500), 2.5) + 0.4 * saturate(caw * 0.5, 3)
        caw *= env_points(d, [(0, 0), (0.02, 1), (d * 0.7, 0.7), (d, 0)])
        caw = caw * (0.75 + 0.25 * np.abs(white(d, rng)))
        place(x, caw, samples(rng.uniform(0, dur - d)), rng.uniform(0.25, 0.6))
    wings = grains(dur, rng, 30, lambda r: lowpass(white(0.05, r), 1800) * env_ad(0.05, 0.004, 0.015) * r.uniform(0.2, 0.6))
    x = mix((x, 1.0), (wings, 0.5))
    return reverb(x, rng, 1.4, 0.5, wet=0.3, brightness=4000)


def genjutsu_shatter(rng, v):
    """The illusion breaks like glass: a bright crack, a cascade of falling shards, the world rushing back."""
    p = vary(rng, 0.04)
    dur = 1.6
    n = samples(dur)
    crack_ = click(rng, 0.006, 2500, 15000)
    f = 2900 * p
    shards = grains(dur, rng, 60, lambda r: modal([r.uniform(2500, 7000) * p, r.uniform(5000, 11000) * p], [0.05, 0.03], [1, 0.4], 0.12, r) * r.uniform(0.1, 0.5),
                    density_env=lambda u: np.exp(-u * 3.0))
    ring = modal([f, f * 1.33, f * 1.81], [0.4, 0.3, 0.2], [1, 0.6, 0.3], dur, rng)
    rush = sweep_filter(pink(dur, rng), np.geomspace(300, 4000, n), q=0.8) * env_points(dur, [(0, 0), (0.15, 0.6), (0.6, 0.3), (dur, 0)])
    x = mix((crack_, 1.0), (shards, 0.6), (ring, 0.25), (rush, 0.35))
    return reverb(x, rng, 1.2, 0.4, wet=0.25, brightness=9000)


def genjutsu_drone(rng, v):
    """The illusion's world (a seamless loop): a low, slowly beating drone with a reversed shimmer."""
    dur = 8.0
    t = t_axis(dur)
    x = 0
    for f, a in ((41, 1.0), (61.5, 0.5), (82, 0.35), (123, 0.15)):
        fq = round(f * dur) / dur
        fb = round((f * 1.012) * dur) / dur
        x = x + a * (np.sin(2 * np.pi * fq * t) + 0.7 * np.sin(2 * np.pi * fb * t))
    air = bandpass(pink(dur, rng, circular=True), 200, 1200, circular=True) * 0.25
    x = x * 0.2 + air * (0.6 + 0.4 * np.sin(2 * np.pi * (2 / dur) * t))
    x = reverb(x, rng, 2.0, 0.8, wet=0.4, brightness=1500, circular=True)
    return loopify(highpass(x, 25, circular=True))


# ------------------------------------------------------------------ the list
# event id -> (recipe, variants, peak dBFS, loop?)
# Peaks: hits and impacts loud (about -1 dB, like vanilla's), UI very quiet, ambience low.


# ------------------------------------------------------------------ Aburame insects (docs/ABURAME.md)

def _buzz(rng, dur, n, f_lo, f_hi, rasp):
    """Many tiny wingbeats at once: detuned buzzing tones, each fluttering on its own, through a rasp."""
    t = t_axis(dur)
    x = np.zeros_like(t)
    for _ in range(n):
        f = rng.uniform(f_lo, f_hi)
        drift = 1.0 + 0.03 * np.sin(2 * np.pi * rng.uniform(0.2, 0.9) * t + rng.uniform(0, 6.28))
        ph = np.cumsum(2 * np.pi * f * drift / SR) + rng.uniform(0, 6.28)
        tone = np.sin(ph) + 0.5 * np.sin(2 * ph) + 0.3 * np.sin(3 * ph)
        flutter = 0.5 + 0.5 * np.sin(2 * np.pi * rng.uniform(8, 28) * t + rng.uniform(0, 6.28))
        x += tone * flutter * rng.uniform(0.4, 1.0)
    x /= max(1.0, np.max(np.abs(x)))
    hiss = bandpass(white(dur, rng), 2000, 7000) * 0.25
    return saturate(bandpass(x, f_lo * 0.8, 5000) * rasp, 2.2) + hiss


def insect_hum_small(rng, v):
    """A small swarm: a thin, restless rasping hum that swells in and out (2.5 s)."""
    dur = 2.5
    x = _buzz(rng, dur, 40, 260 * vary(rng, 0.05), 420, 1.4)
    return fade(x * env_swell(dur, 0.5, 1.5), 0.25, 0.6)


def insect_hum_large(rng, v):
    """A big swarm: a deep, thick roar of thousands of wings, with a low body under it."""
    dur = 3.0
    x = _buzz(rng, dur, 90, 150 * vary(rng, 0.05), 330, 1.8)
    body = lowpass(brown(dur, rng), 240) * 0.6
    return fade((x + body) * env_swell(dur, 0.5, 1.2), 0.3, 0.7)


def insect_itch(rng, v):
    """Something crawling on you: tiny dry scratches."""
    dur = 0.5
    x = grains(dur, rng, 70, lambda r: highpass(white(0.004, r), 3000) * r.uniform(0.3, 1.0))
    return fade(x, 0.01, 0.1)


def insect_burst(rng, v):
    """Insects pour out of a body: a rush of air and a buzzing swell."""
    dur = 0.9
    air = whoosh(rng, dur, 400, 3000, peak_at=0.3)
    buzz = _buzz(rng, dur, 50, 220, 380, 1.5) * env_ad(dur, 0.08, 0.4)
    return fade(air * 0.6 + buzz * 0.7, 0.005, 0.2)


def insect_recall(rng, v):
    """Swarms coming home: a buzz fading as it sinks back into the body."""
    dur = 1.0
    x = _buzz(rng, dur, 50, 240, 400, 1.4)
    env = np.linspace(1.0, 0.0, len(x)) ** 1.5
    return fade(lowpass(x * env, 2600), 0.02, 0.2)


def news_scroll(rng, v):
    """World news, regional: a paper scroll unrolling (dry rustle sweeping up) and a soft wooden tap at the end."""
    p = vary(rng, 0.05)
    dur = 0.9
    x = np.zeros(samples(dur))
    rustle = bandpass(white(0.7, rng), 1400 * p, 7000 * p) * env_points(0.7, [(0, 0), (0.08, 0.6), (0.5, 1), (0.7, 0)])
    place(x, rustle, 0, 0.55)
    for i in range(7):  # the paper's little catches as it unrolls
        place(x, click(rng, 0.005, 1200, 6000), int((0.05 + i * 0.085) * SR), 0.25)
    place(x, thump(420 * p, 300 * p, 0.08, 0.02), int(0.72 * SR), 0.5)
    return reverb(x, rng, 0.35, 0.06, wet=0.18, brightness=5000)


def news_drum(rng, v):
    """World news, world: one big war drum (taiko) hit, a deep skin boom with a long room tail."""
    p = vary(rng, 0.04)
    dur = 2.2
    x = np.zeros(samples(dur))
    place(x, thump(110 * p, 55 * p, 1.4, 0.35), 0, 1.0)
    place(x, thump(220 * p, 120 * p, 0.25, 0.06), 0, 0.45)
    slap = bandpass(white(0.06, rng), 300, 2500, order=2) * env_ad(0.06, 0.0008, 0.02)
    place(x, slap, 0, 0.5)
    return reverb(x, rng, 0.9, 0.12, wet=0.3, brightness=3000)


def news_bird_cry(rng, v):
    """The message bird: a hawk's long falling scream, thin and hoarse, answered by the open air."""
    p = vary(rng, 0.05)
    x = np.zeros(samples(1.9))
    for start, long, top, gain in (((0.0, 0.95, 3050, 1.0), (1.02, 0.42, 2850, 0.45)) if v else ((0.0, 1.15, 3150, 1.0),)):
        n = samples(long)
        u = np.linspace(0, 1, n)
        f = top * p * np.interp(u, [0, 0.07, 0.2, 0.7, 1], [0.70, 1.0, 0.985, 0.84, 0.62])
        f = f * (1 + 0.012 * np.sin(2 * np.pi * 31 * u * long) + 0.010 * smooth_random(long, rng, 60)[:n])
        body = sine(f) + 0.42 * sine(f * 2) + 0.16 * sine(f * 3)
        body += 0.30 * sine(f * 0.5)  # the rasp under it
        rough = 0.72 + 0.28 * np.sin(2 * np.pi * 74 * u * long)
        hiss = sweep_filter(white(long, rng)[:n], f * 1.02, q=7.0)
        env = np.interp(u, [0, 0.05, 0.3, 0.75, 1], [0, 1, 0.9, 0.55, 0])
        place(x, (saturate(body * rough * 0.7, 1.6) + 1.1 * hiss) * env, int(start * SR), 0.6 * gain)
    return reverb(x, rng, 1.3, 0.35, wet=0.34, brightness=4200)


def news_bird_wings(rng, v):
    """Big wings: four strong beats, each a push of air with the feathers snapping at its end."""
    x = np.zeros(samples(1.8))
    at = 0.03
    for i in range(5):
        long = 0.24 + 0.02 * rng.random()
        n = samples(long)
        push = sweep_filter(white(long, rng)[:n], np.interp(np.linspace(0, 1, n), [0, 0.45, 1], [180, 620, 240]), q=1.2) * np.sin(np.linspace(0, np.pi, n)) ** 1.5
        place(x, push, int(at * SR), 1.5 * (1 - 0.13 * i))
        for k in range(5):
            place(x, click(rng, 0.006, 700, 3800), int((at + long * 0.5 + 0.008 * k * (1 + rng.random())) * SR), 0.16 * (1 - 0.13 * i))
        at += 0.27 + 0.03 * i
    return reverb(x, rng, 0.4, 0.08, wet=0.14, brightness=3500)


# ------------------------------------------------------------------ impact feel and power moments (unique runs wave 2)

def impact_echo(rng, v):
    """The tail of a big hit rolling away: a soft low boom and a long dark room, no attack."""
    p = vary(rng, 0.06)
    dur = 1.8
    boom = thump(70 * p, 34 * p, 1.1, 0.3)
    air = lowpass(brown(dur, rng), 260 * p) * env_points(dur, [(0, 0), (0.05, 1), (0.6, 0.45), (dur, 0)])
    x = mix((boom, 0.9), (air, 0.35))
    x = fade(pad_to(x, dur), 0.03, 0.5)
    return reverb(x, rng, 1.6, 0.35, wet=0.55, brightness=1400)


def impact_ground(rng, v):
    """The ground giving way under a blow: a split crack, a dull thud and grit spilling."""
    p = vary(rng, 0.08)
    dur = 0.9
    x = np.zeros(samples(dur))
    t = 0.0
    for i in range(rng.integers(2, 4)):
        place(x, crack(rng, 0.05, 180 * p, 3800 * p, rng.uniform(0.004, 0.009)) * (1.0 - i * 0.2), samples(t))
        t += rng.uniform(0.01, 0.03)
    body = thump(95 * p, 40 * p, 0.35, 0.08)
    grit = grains(0.6, rng, 34, lambda r: crack(r, 0.02, 700, 3800, 0.002) * r.uniform(0.05, 0.35),
                  density_env=lambda u: 1 - u)
    x = mix((x, 0.9), (body, 1.0), (place(np.zeros(samples(dur)), grit, samples(0.06)), 0.45))
    return reverb(saturate(x, 2.0), rng, 0.7, 0.16, wet=0.16, brightness=2800)


def impact_frame(rng, v):
    """The impact frame: a sharp metallic shing over a sub drop, cut short."""
    p = vary(rng, 0.04)
    dur = 0.9
    ring = modal([2400 * p, 3720 * p, 5150 * p, 7300 * p], [0.25, 0.18, 0.12, 0.08], [1.0, 0.6, 0.4, 0.25], dur, rng)
    hiss = highpass(white(0.25, rng), 4000) * env_ad(0.25, 0.001, 0.06)
    sub = thump(60 * p, 30 * p, 0.7, 0.2)
    x = mix((ring, 0.35), (hiss, 0.35), (sub, 1.0), (click(rng, 0.004, 3000, 12000), 0.7))
    return reverb(saturate(x, 1.8), rng, 0.8, 0.18, wet=0.22, brightness=4000)


def power_rise(rng, v):
    """Power gathering: a rising roar of wind over a swelling low hum."""
    p = vary(rng, 0.05)
    dur = 1.6
    wind = whoosh(rng, dur, 180 * p, 2600 * p, peak_at=0.85, q=1.2, body=0.4)
    f = glide(55 * p, 95 * p, dur)
    hum = (saw(f, harmonics=12) * 0.5 + sine(f)) * env_swell(dur, 0.9)
    x = mix((wind, 0.8), (saturate(hum * 1.5, 2), 0.6))
    return fade(x, 0.05, 0.08)


def power_burst(rng, v):
    """A form bursting on: a huge boom, a shockwave of air and stones settling."""
    p = vary(rng, 0.06)
    dur = 2.0
    boom = thump(90 * p, 28 * p, 1.2, 0.28)
    blast = lowpass(white(0.5, rng), 1800 * p) * env_ad(0.5, 0.002, 0.12)
    wind = whoosh(rng, 1.4, 120 * p, 1400 * p, peak_at=0.15, q=1.0, body=0.5)
    stones = grains(1.2, rng, 24, lambda r: crack(r, 0.03, 200, 2500, r.uniform(0.003, 0.008)) * r.uniform(0.05, 0.3),
                    density_env=lambda u: 1 - u)
    x = mix((boom, 1.0), (saturate(blast * 2, 2), 0.6), (place(np.zeros(samples(dur)), wind, 0), 0.5),
            (place(np.zeros(samples(dur)), stones, samples(0.25)), 0.3))
    return reverb(saturate(x, 2.2), rng, 1.4, 0.25, wet=0.25, brightness=2600)


def power_exhale(rng, v):
    """A form let go: a long, heavy, shaky breath out, steam hissing off the skin."""
    p = vary(rng, 0.08)
    dur = 1.7
    breath = bandpass(pink(dur, rng), 350 * p, 2200 * p) * env_points(dur, [(0, 0), (0.12, 1), (0.9, 0.6), (dur, 0)])
    breath = breath * (0.75 + 0.25 * smooth_random(dur, rng, 9))
    steam = highpass(white(dur, rng), 5000) * env_points(dur, [(0, 0), (0.2, 0.5), (1.2, 0.3), (dur, 0)])
    x = mix((breath, 1.0), (steam, 0.25))
    return reverb(x, rng, 0.4, 0.08, wet=0.12, brightness=4000)


# ------------------------------------------------------------------ the Gentle Fist (0.56.0)
# Nothing here rings: a palm is a dull thud on cloth and a low pulse that goes through the body after it.

def _swept(rng, dur, noise, points, q, frame=1024):
    """Noise through a filter whose centre walks through `points` (Hz, evenly spaced)."""
    centers = np.interp(np.linspace(0, 1, len(noise)), np.linspace(0, 1, len(points)), points)
    return pad_to(sweep_filter(noise, centers, q=q, frame=frame), dur)[:samples(dur)]


def _loud(x):
    """x at full scale."""
    return x / max(1e-6, float(np.max(np.abs(x))))


def _pulse(rng, f, dur, wobble=0.0):
    """One low heartbeat of chakra: a soft sine that sinks, with enough of its octaves for a small speaker."""
    n = env_ad(dur, 0.012, dur * 0.28)
    x = sum(sine(glide(f * k, f * k * 0.62, dur), dur) * g for k, g in ((1, 1.0), (2, 0.55), (3, 0.3), (4, 0.16))) * n
    return x * (1 + wobble * smooth_random(dur, rng, 14))


def _hand(rng, p, dur):
    """The hand itself: cloth and flesh, dull, round 200-900 Hz."""
    slap = bandpass(pink(dur, rng), 180 * p, 950 * p) * env_ad(dur, 0.0015, dur * 0.2)
    return _loud(slap)


def palm(rng, v):
    """An open hand on a chest: cloth, a dull thud, and the pulse that goes on through."""
    p = vary(rng, 0.09)
    dur = 0.42
    thud = sine(glide(210 * p, 92 * p, 0.12), 0.12) * env_ad(0.12, 0.002, 0.03)
    x = np.zeros(samples(dur))
    place(x, _hand(rng, p, 0.09), 0, 0.85)
    place(x, thud, 0, 1.0)
    place(x, _pulse(rng, 84 * p, 0.3, 0.2), samples(0.05), 0.6)
    return lowpass(x, 2600)


def palm_heavy(rng, v):
    """The whole body behind one palm: a deeper thud, then two pulses, the second fainter, going out of the back."""
    p = vary(rng, 0.07)
    dur = 0.85
    x = np.zeros(samples(dur))
    place(x, _hand(rng, p * 0.8, 0.16), 0, 1.0)
    place(x, sine(glide(170 * p, 58 * p, 0.2), 0.2) * env_ad(0.2, 0.002, 0.055), 0, 1.0)
    place(x, _pulse(rng, 72 * p, 0.42, 0.25), samples(0.07), 0.75)
    place(x, _pulse(rng, 60 * p, 0.42, 0.25), samples(0.3), 0.42)
    air = bandpass(pink(0.4, rng), 220, 1100) * env_ad(0.4, 0.03, 0.1)
    place(x, _loud(air), samples(0.05), 0.4)
    return lowpass(x, 2200)


def fist_gate(rng, v):
    """A chakra gate shuts: something flowing is cut off. A breath stops short, a hollow knock, silence."""
    p = vary(rng, 0.06)
    dur = 0.8
    flow = bandpass(pink(0.26, rng), 300, 1200) * env_points(0.26, [(0, 0.1), (0.22, 1), (0.235, 0), (0.26, 0)])
    knock = modal([150 * p, 236 * p, 391 * p], [0.12, 0.07, 0.04], [1, 0.5, 0.2], 0.4, rng, 0.03)
    x = np.zeros(samples(dur))
    place(x, flow, 0, 0.4)
    place(x, lowpass(knock, 900), samples(0.225), 1.0)
    place(x, _pulse(rng, 46 * p, 0.45), samples(0.27), 0.7)
    return x


def fist_last(rng, v):
    """The last point closes: the heartbeat slows, once, twice, and does not come again."""
    dur = 2.0
    x = np.zeros(samples(dur))
    for at, g, f in ((0.0, 1.0, 70), (0.14, 0.7, 60), (0.72, 0.75, 62), (0.88, 0.45, 54), (1.55, 0.28, 48)):
        place(x, _pulse(rng, f, 0.34), samples(at), g)
    hush = lowpass(pink(dur, rng), 420) * env_points(dur, [(0, 0.5), (0.5, 0.35), (1.6, 0), (dur, 0)])
    return mix((x, 1.0), (hush, 0.35))


def fist_trigram(rng, v):
    """The trigram is full: a wide low hum opens under the feet."""
    p = vary(rng, 0.04)
    dur = 1.1
    hum = sum(sine(np.full(samples(dur), f * p), dur) * g for f, g in ((82, 1.0), (123, 0.55), (164, 0.35), (246, 0.12)))
    hum = hum * env_points(dur, [(0, 0), (0.16, 1), (0.45, 0.6), (dur, 0)])
    air = bandpass(pink(dur, rng), 250, 900) * env_points(dur, [(0, 0), (0.12, 1), (0.6, 0.2), (dur, 0)])
    return mix((hum, 1.0), (air, 0.3))


def fist_field(rng, v):
    """64 Palms: the field opens. A held breath, the ground hums, and one slow sweep of the arms."""
    p = vary(rng, 0.04)
    dur = 1.7
    n = samples(dur)
    hum = sum(sine(glide(f * p * 0.96, f * p, dur), dur) * g for f, g in ((58, 1.0), (87, 0.7), (174, 0.22)))[:n]
    hum = hum * env_points(dur, [(0, 0), (0.5, 1), (1.1, 0.7), (dur, 0)])
    sweep = _swept(rng, dur, pink(dur, rng), [260, 620, 900, 560, 320, 240], 1.6) * env_points(dur, [(0, 0), (0.45, 1), (0.95, 0.1), (dur, 0)])
    return reverb(mix((hum, 1.0), (sweep, 0.55)), rng, 0.6, 0.12, wet=0.15, brightness=1800)


def fist_rotation(rng, v):
    """The Rotation: air dragged round and round, a whoosh for every turn, a low drone inside it."""
    p = vary(rng, 0.05)
    dur = 1.35
    t = t_axis(dur)
    turns = 0.5 + 0.5 * np.sin(2 * np.pi * 5.6 * p * t - 1.2)
    wind = sweep_filter(pink(dur, rng), 420 + 520 * turns, q=1.2) * (0.35 + 0.65 * turns)
    body = sine(glide(96 * p, 118 * p, dur), dur) * (0.6 + 0.4 * turns)
    x = mix((wind, 1.0), (body, 0.5))
    return x * env_points(dur, [(0, 0), (0.08, 1), (dur - 0.3, 0.85), (dur, 0)])


def fist_blades(rng, v):
    """Thin blades of chakra: two or three quick breaths of air, high and soft."""
    dur = 0.4
    x = np.zeros(samples(dur))
    for i in range(int(rng.integers(2, 4))):
        d = 0.13 + 0.05 * rng.random()
        c = 1700 + 1500 * rng.random()
        cut = _swept(rng, d, white(d, rng), [c * 1.5, c * 0.7], 2.4, 256) * env_swell(d, 0.45, 2.0)
        place(x, cut, samples(0.02 + i * 0.085 + 0.02 * rng.random()), 0.8 - 0.15 * i)
    return x


def fist_lions(rng, v):
    """The Twin Lions: two low roars that start apart and end together, fire breathing under them."""
    dur = 1.9
    x = np.zeros(samples(dur))
    for i, (at, f) in enumerate(((0.0, 74), (0.13, 88))):
        d = 1.45
        p = vary(rng, 0.05)
        pitch = f * p * np.interp(np.linspace(0, 1, samples(d)), [0, 0.2, 0.6, 1], [0.8, 1.25, 1.1, 0.7])
        pitch = pitch * (1 + 0.05 * smooth_random(d, rng, 22))
        roar = saw(pitch, d, 36) * (0.65 + 0.35 * smooth_random(d, rng, 34))
        roar = mix((bandpass(roar, 90, 520), 1.0), (bandpass(roar, 700, 1500), 0.45), (bandpass(pink(d, rng), 250, 1900), 0.4))
        place(x, saturate(_loud(roar), 1.8) * env_points(d, [(0, 0), (0.18, 1), (0.8, 0.7), (d, 0)]), samples(at), 0.7)
    fire = lowpass(brown(dur, rng), 700) * (0.6 + 0.4 * smooth_random(dur, rng, 12)) * env_points(dur, [(0, 0.2), (0.4, 1), (dur, 0)])
    return reverb(mix((x, 1.0), (_loud(fire), 0.35)), rng, 0.7, 0.16, wet=0.18, brightness=2600)


def fist_bite(rng, v):
    """A lion's jaws close on it: a short growl, a snap without any metal, and the pulse torn out."""
    p = vary(rng, 0.08)
    dur = 0.75
    x = np.zeros(samples(dur))
    d = 0.24
    growl = bandpass(saw(glide(96 * p, 130 * p, d), d, 30) * (0.6 + 0.4 * smooth_random(d, rng, 60)), 100, 900)
    place(x, saturate(_loud(growl), 2.0) * env_swell(d, 0.8, 1.5), 0, 0.6)
    place(x, lowpass(white(0.05, rng), 2400) * env_ad(0.05, 0.001, 0.01), samples(0.21), 0.8)
    place(x, sine(glide(150 * p, 58 * p, 0.16), 0.16) * env_ad(0.16, 0.001, 0.045), samples(0.21), 1.0)
    rip = _swept(rng, 0.36, pink(0.36, rng), [1400, 300], 1.5, 512)
    place(x, rip * env_ad(0.36, 0.02, 0.1), samples(0.26), 0.55)
    return x


def fist_gentle_gate(rng, v):
    """A gentle gate opens: a deep breath in, a low knock behind the ribs, and warmth spreading outwards."""
    p = vary(rng, 0.05)
    dur = 1.5
    breath = bandpass(pink(0.7, rng), 300, 1500) * env_swell(0.7, 0.75, 1.6)
    x = np.zeros(samples(dur))
    place(x, breath, 0, 0.45)
    place(x, _pulse(rng, 84 * p, 0.4), samples(0.55), 1.0)
    d = 0.9
    warm = sum(sine(np.full(samples(d), f * p), d) * g for f, g in ((131, 0.8), (196, 0.5), (262, 0.3)))
    place(x, warm * env_points(d, [(0, 0), (0.12, 1), (d, 0)]), samples(0.58), 0.4)
    return reverb(x, rng, 0.5, 0.1, wet=0.14, brightness=2400)


def sun_wakes(rng, v):
    """The Sun's Eye: a held silence, then a wide warm swell with a heartbeat under it and air rushing outwards."""
    dur = 2.8
    n = samples(dur)
    x = np.zeros(n)
    rise = bandpass(pink(0.6, rng), 200, 1100) * env_swell(0.6, 0.95, 2.6)
    place(x, rise, 0, 0.5)
    d = 2.2
    swell = sum(sine(glide(f * 0.985, f, d), d) * g for f, g in ((98, 1.0), (147, 0.7), (196, 0.55), (247, 0.35), (294, 0.3), (392, 0.12)))
    swell = swell * env_points(d, [(0, 0), (0.05, 1), (0.7, 0.75), (d, 0)]) * (0.88 + 0.12 * smooth_random(d, rng, 6))
    place(x, swell, samples(0.58), 0.6)
    place(x, sine(glide(72, 34, 0.5), 0.5) * env_ad(0.5, 0.003, 0.14), samples(0.58), 1.0)
    for i in range(3):
        place(x, _pulse(rng, 60, 0.3), samples(1.15 + i * 0.42), 0.4 - 0.1 * i)
    wave = lowpass(pink(1.2, rng), 1600) * env_points(1.2, [(0, 0), (0.04, 1), (0.4, 0.35), (1.2, 0)])
    place(x, wave, samples(0.58), 0.5)
    return reverb(x, rng, 1.0, 0.25, wet=0.22, brightness=3200)


def seal_closes(rng, v):
    """The caged bird closes: a scratch like a nail over slate, a blow deep in the skull, then one thin note that won't stop."""
    p = vary(rng, 0.03)
    dur = 3.6
    n = samples(dur)
    x = np.zeros(n)
    scratch = bandpass(pink(0.42, rng), 2300, 5200) * env_points(0.42, [(0, 0), (0.05, 1), (0.16, 0.25), (0.22, 0.9), (0.42, 0)]) * (0.4 + 0.6 * np.abs(smooth_random(0.42, rng, 60)))
    place(x, scratch, 0, 0.5)
    place(x, sine(glide(96, 30, 0.6), 0.6) * env_ad(0.6, 0.002, 0.16), samples(0.42), 1.0)
    place(x, lowpass(pink(0.5, rng), 500) * env_ad(0.5, 0.002, 0.1), samples(0.42), 0.7)
    d = 3.1
    ring = sum(sine(np.full(samples(d), f * p), d) * g for f, g in ((3140, 0.5), (3171, 0.4), (4710, 0.1)))
    ring = ring * env_points(d, [(0, 0), (0.06, 1), (1.6, 0.55), (d, 0)])
    place(x, ring, samples(0.45), 0.22)
    grind = bandpass(pink(2.4, rng), 90, 340) * env_points(2.4, [(0, 0), (0.3, 1), (1.7, 0.6), (2.4, 0)]) * (0.45 + 0.55 * np.abs(smooth_random(2.4, rng, 17)))
    place(x, grind, samples(0.5), 0.75)
    for i in range(3):
        place(x, _pulse(rng, 58 - 4 * i, 0.32), samples(0.95 + 0.72 * i), 0.75)
    return x


def seal_opens(rng, v):
    """The mark comes off: it crackles away like paper in a fire, and something light beats its wings and is gone."""
    dur = 2.8
    x = np.zeros(samples(dur))
    fire = bandpass(pink(1.5, rng), 900, 5200) * env_points(1.5, [(0, 0), (0.12, 0.8), (0.9, 0.5), (1.5, 0)])
    place(x, fire * (0.25 + 0.75 * np.abs(smooth_random(1.5, rng, 45))), 0, 0.4)
    for i in range(9):
        at = 1.15 + i * 0.105 + rng.uniform(0, 0.02)
        place(x, bandpass(pink(0.11, rng), 420, 1900) * env_ad(0.11, 0.012, 0.035), samples(at), 0.7 * (1 - i / 11))
    for k, (f, at) in enumerate(((587, 1.0), (784, 1.14), (1175, 1.3))):
        place(x, sine(np.full(samples(1.3), f), 1.3) * env_ad(1.3, 0.01, 0.4), samples(at), 0.16)
    return reverb(x, rng, 0.9, 0.2, wet=0.22, brightness=3600)


# ------------------------------------------------------------------ the Rinnegan

def _bowl(f, dur, rng, hard=0.35, long=1.0):
    """A singing bowl: a few partials far from a chord, each a pair that beats slowly against itself."""
    t = t_axis(dur)
    out = np.zeros_like(t)
    for ratio, amp, tau, beat in ((1.0, 1.0, 1.9, 0.9), (2.76, 0.55, 1.1, 1.7), (5.40, 0.24, 0.55, 2.6), (8.93, 0.09, 0.25, 4.1)):
        b = beat * rng.uniform(0.85, 1.15)
        ph = rng.uniform(0, 6.28)
        pair = np.sin(2 * np.pi * (f * ratio - b / 2) * t + ph) + np.sin(2 * np.pi * (f * ratio + b / 2) * t)
        out += amp * 0.5 * pair * np.exp(-t / (tau * long))
    out *= 1 - np.exp(-t / 0.006)
    knock = bandpass(white(0.05, rng) * env_ad(0.05, 0.001, 0.012), 300, 2200)
    place(out, knock, 0, hard)
    return out


def rinne_drop(rng, v):
    """One drop into still water, in a very large quiet place."""
    x = np.zeros(samples(1.2))
    place(x, sine(glide(520, 1250, 0.09)) * env_ad(0.09, 0.004, 0.03), samples(0.01), 0.8)
    place(x, sine(glide(900, 1500, 0.05)) * env_ad(0.05, 0.003, 0.015), samples(0.12), 0.3)
    return reverb(x, rng, 2.4, 0.7, wet=0.55, brightness=4200)


def rinne_bowl(rng, v):
    """A bowl struck once."""
    return reverb(_bowl(294, 3.4, rng), rng, 1.8, 0.6, wet=0.22, brightness=4200)


def rinne_open(rng, v):
    """The rings open: the breath is drawn in, the world knocks once, and six rings go outward, each a bowl higher than the last."""
    dur = 5.2
    x = np.zeros(samples(dur))
    at = 0.42
    draw = sweep_filter(pink(at, rng) + 0.5 * white(at, rng), np.geomspace(380, 5200, samples(at)), q=1.5) * env_swell(at, at - 0.015, 2.6)
    place(x, draw, 0, 0.75)
    place(x, sine(glide(46, 150, at)) * env_swell(at, at - 0.01, 2.2), 0, 0.5)
    place(x, saturate(thump(128, 31, 1.3, 0.30), 2.4), samples(at), 1.5)
    place(x, lowpass(white(0.12, rng), 3600) * env_ad(0.12, 0.0008, 0.018), samples(at), 0.9)
    for i, (f, g) in enumerate(((98, 1.0), (147, 0.8), (196, 0.62), (294, 0.5), (440, 0.34), (588, 0.24))):
        when = at + 0.02 + 0.115 * i
        place(x, _bowl(f, dur - when, rng, 0.12, 1.15 - 0.09 * i), samples(when), g)
        ring = sweep_filter(white(0.7, rng), np.geomspace(900 + 420 * i, 260 + 90 * i, samples(0.7)), q=3.2) * env_ad(0.7, 0.012, 0.16) # it goes past you, and on
        place(x, ring, samples(when), 0.42 - 0.04 * i)
    air = sweep_filter(pink(2.8, rng), np.geomspace(2800, 240, samples(2.8)), q=1.2) * env_points(2.8, [(0, 0), (0.03, 1), (0.8, 0.4), (2.8, 0)])
    place(x, air, samples(at), 0.5)
    return reverb(saturate(x, 1.3), rng, 2.6, 0.8, wet=0.27, brightness=4200)


def rinne_turn(rng, v):
    """The wheel turns one place: a low wooden click and a short bowl."""
    x = _bowl(392 * vary(rng, 0.01), 1.3, rng, 0.0, 0.42) * 0.8
    place(x, modal([170, 330, 610], [0.05, 0.03, 0.02], [1, 0.6, 0.3], 0.2, rng), 0, 0.9)
    return reverb(x, rng, 0.9, 0.3, wet=0.18, brightness=3400)


def rinne_push(rng, v):
    """Everything goes away from the hand: the air is held for a blink, a flat hard blow with a hollow in the middle of it, and what stood there clatters off."""
    p = vary(rng, 0.04)
    x = np.zeros(samples(1.7))
    at = 0.045
    place(x, sweep_filter(white(at, rng), np.geomspace(900, 6500, samples(at)), q=1.8) * env_swell(at, at - 0.004, 2.0), 0, 0.5)
    place(x, saturate(thump(168 * p, 33 * p, 0.7, 0.15), 3.0), samples(at), 1.25)
    place(x, lowpass(white(0.05, rng) * env_ad(0.05, 0.0004, 0.009), 7000), samples(at), 1.2)
    hollow = sum(biquad_bandpass(pink(0.42, rng), f * p, 7) * g for f, g in ((178, 1.0), (412, 0.7), (735, 0.38))) # the palm of a hand as wide as a room
    place(x, norm(hollow * env_ad(0.42, 0.006, 0.10)), samples(at), 0.85)
    place(x, sweep_filter(white(0.75, rng) + 0.5 * pink(0.75, rng), np.geomspace(5200, 210, samples(0.75)), q=1.0) * env_ad(0.75, 0.002, 0.15), samples(at), 0.85)
    place(x, _bowl(147 * p, 1.4, rng, 0, 0.35), samples(at), 0.34)
    bits = grains(0.8, rng, 30, lambda r: crack(r, 0.05, 260, 4200, 0.008) * r.uniform(0.15, 0.7), density_env=lambda u: 1 - u)
    place(x, bits, samples(at + 0.13), 0.42)
    place(x, lowpass(brown(1.1, rng), 260) * env_ad(1.1, 0.02, 0.26), samples(at + 0.02), 0.8)
    return reverb(body(saturate(x, 1.8), 1.1), rng, 1.3, 0.38, wet=0.20, brightness=3000)


def rinne_great_push(rng, v):
    """It comes out of a second without any sound. The blow; the ground tearing in a circle that runs away from you; the front of air behind it; and the
    same blow again from the hills, three times, while what went up comes down."""
    p = vary(rng, 0.03)
    dur = 9.0
    x = np.zeros(samples(dur))
    hit = np.zeros(samples(3.0)) # the blow by itself, because the hills give it back
    place(hit, sine(glide(150 * p, 19 * p, 2.8)) * env_ad(2.8, 0.002, 0.62), 0, 1.5)
    place(hit, saturate(sine(glide(310 * p, 46 * p, 0.8)) * env_ad(0.8, 0.001, 0.16), 5), 0, 0.8)
    place(hit, saturate(lowpass(white(0.5, rng), 6800) * env_ad(0.5, 0.0006, 0.085), 4), 0, 1.1)
    place(x, hit, 0, 1.0)
    place(x, saturate(lowpass(white(0.22, rng), 3200) * env_ad(0.22, 0.0008, 0.05), 3), samples(0.17), 0.8) # its edge passes you
    n = 3.4
    tear = saw(glide(118 * p, 31, n), harmonics=30) * (0.45 + 0.55 * np.abs(smooth_random(n, rng, 26))) # earth, not a machine: it stutters
    tear = saturate(bandpass(tear + 1.6 * brown(n, rng), 60, 1100), 4) * env_points(n, [(0, 0.2), (0.10, 1), (1.0, 0.7), (n, 0)])
    place(x, tear, samples(0.05), 0.75)
    front = sweep_filter(pink(4.4, rng) + 0.6 * white(4.4, rng), np.geomspace(4600, 150, samples(4.4)), q=0.9) * env_points(4.4, [(0, 0.9), (0.20, 1), (1.5, 0.45), (4.4, 0)])
    place(x, front, samples(0.06), 0.95)
    for i, (when, low, g) in enumerate(((1.15, 900, 0.46), (2.05, 560, 0.31), (3.25, 340, 0.22))):
        place(x, lowpass(hit, low), samples(when + 0.05 * rng.random()), g)
    up = grains(5.6, rng, 46, lambda r: crack(r, 0.10, 110, 2600, 0.022) * r.uniform(0.2, 1.0), density_env=lambda u: np.exp(-((u - 0.36) / 0.26) ** 2))
    place(x, up, samples(0.7), 0.62)
    for _ in range(9): # the large ones
        place(x, thump(rng.uniform(70, 125), rng.uniform(30, 45), 0.4, 0.09), samples(rng.uniform(1.4, 5.0)), rng.uniform(0.25, 0.6))
    place(x, lowpass(brown(7.6, rng), 210) * env_points(7.6, [(0, 0), (0.1, 1), (2.2, 0.55), (7.6, 0)]) * (0.8 + 0.3 * smooth_random(7.6, rng, 5)), 0, 1.2)
    place(x, _bowl(73.4 * p, 7.0, rng, 0, 2.2), samples(0.04), 0.42)
    place(x, _bowl(147 * p, 6.0, rng, 0, 1.9), samples(0.04), 0.16)
    return reverb(saturate(x, 1.7), rng, 3.0, 0.9, wet=0.24, brightness=2400)


def rinne_pull(rng, v):
    """The air runs backwards into the hand and shuts."""
    p = vary(rng, 0.04)
    x = np.zeros(samples(0.95))
    rush = sweep_filter(pink(0.5, rng) + 0.4 * white(0.5, rng), np.geomspace(300, 3600, samples(0.5)), q=1.6) * env_swell(0.5, 0.46, 2.4)
    place(x, rush, 0, 1.0)
    place(x, sine(glide(40 * p, 130 * p, 0.46)) * env_swell(0.46, 0.44, 2.0), 0, 0.8)
    place(x, thump(150 * p, 55 * p, 0.3, 0.07), samples(0.45), 1.2)
    return reverb(x, rng, 0.9, 0.3, wet=0.16, brightness=2800)


def rinne_moon(rng, v):
    """The seed leaves the hands: a very low note that climbs, stone grinding loose under it, a bowl far above."""
    dur = 7.0
    x = np.zeros(samples(dur))
    t = t_axis(dur)
    place(x, sine(glide(26, 44, dur)) * env_points(dur, [(0, 0), (0.6, 0.8), (5.4, 1), (dur, 0)]) * (0.75 + 0.25 * np.sin(2 * np.pi * 3.1 * t)), 0, 1.3)
    place(x, lowpass(brown(5.6, rng), 330) * env_points(5.6, [(0, 0), (1.6, 0.8), (4.0, 1), (5.6, 0)]) * (0.55 + 0.45 * np.abs(smooth_random(5.6, rng, 8))), samples(1.2), 1.3)
    stones = grains(5.0, rng, 16, lambda r: crack(r, 0.12, 80, 1100, 0.03) * r.uniform(0.2, 0.9))
    place(x, stones, samples(1.6), 0.55)
    place(x, _bowl(110, 6.0, rng, 0.1, 1.9), samples(0.2), 0.45)
    place(x, _bowl(311, 4.0, rng, 0.1, 1.4), samples(1.5), 0.16)
    return reverb(body(saturate(x, 1.6), 2.2), rng, 2.4, 0.7, wet=0.25, brightness=1900)


def rinne_trade(rng, v):
    """Two places turned over like a coin: a breath in, a coin's short ring that speeds up, and the air of the one shut into the other."""
    p = vary(rng, 0.03)
    x = np.zeros(samples(0.8))
    place(x, sweep_filter(pink(0.13, rng) + 0.5 * white(0.13, rng), np.geomspace(500, 5200, samples(0.13)), q=1.5) * env_swell(0.13, 0.115, 2.6), 0, 0.75)
    at = 0.0
    for i in range(6):  # the coin on its edge, faster and faster
        place(x, modal([2350 * p, 3870 * p, 6120 * p], [0.05, 0.03, 0.02], [1, 0.6, 0.35], 0.09, rng), samples(at), 0.10 + 0.045 * i)
        at += 0.034 * 0.76 ** i
    shut = 0.118
    place(x, thump(210 * p, 58 * p, 0.22, 0.045), samples(shut), 1.25)
    place(x, saturate(bandpass(white(0.05, rng), 700, 6500) * env_ad(0.05, 0.0008, 0.011), 2.5), samples(shut), 0.85)
    place(x, saturate(bandpass(white(0.05, rng), 500, 4200) * env_ad(0.05, 0.0008, 0.010), 2.5), samples(shut + 0.021), 0.6)
    place(x, _bowl(523 * p, 0.6, rng, 0, 0.16), samples(shut), 0.30)
    return reverb(x, rng, 0.7, 0.22, wet=0.16, brightness=4600)


def rinne_swallow(rng, v):
    """Something is drunk: a wet rush that narrows to nothing, and a stomach far below that takes it."""
    p = vary(rng, 0.05)
    x = np.zeros(samples(0.75))
    d = 0.34
    t = t_axis(d)
    gulp = sweep_filter(pink(d, rng), np.geomspace(2600, 260, samples(d)), q=3.4) * env_points(d, [(0, 0), (0.03, 0.9), (0.22, 1), (d, 0)])
    place(x, gulp * (0.7 + 0.3 * np.sin(2 * np.pi * (17 + 30 * t) * t)), 0, 1.0)
    place(x, sine(glide(310 * p, 92 * p, 0.30)) * env_points(0.30, [(0, 0), (0.05, 0.7), (0.24, 0.8), (0.30, 0)]), samples(0.02), 0.45)
    place(x, sine(glide(74 * p, 38 * p, 0.34)) * env_ad(0.34, 0.012, 0.10), samples(0.29), 1.1)
    for k in range(3):  # three small bubbles
        f = rng.uniform(380, 720) * p
        place(x, sine(glide(f, f * 1.8, 0.035)) * env_ad(0.035, 0.004, 0.012), samples(0.26 + 0.045 * k + rng.uniform(0, 0.02)), 0.22)
    return reverb(x, rng, 1.0, 0.35, wet=0.20, brightness=2600)


def rinne_give(rng, v):
    """All of it again, the other way: the throat opens, and every voice it had swallowed comes out at once."""
    p = vary(rng, 0.03)
    dur = 2.6
    x = np.zeros(samples(dur))
    place(x, sweep_filter(pink(0.16, rng), np.geomspace(240, 1500, samples(0.16)), q=2.2) * env_swell(0.16, 0.15, 2.0), 0, 0.8)
    at = 0.15
    place(x, thump(140 * p, 31 * p, 0.7, 0.20), samples(at), 1.6)
    place(x, saturate(lowpass(white(0.2, rng), 6000) * env_ad(0.2, 0.001, 0.045), 2.6), samples(at), 0.8)
    for i, f in enumerate((139, 185, 233, 311)):  # the colours, one behind the other, rising
        n = 1.5 - i * 0.12
        w = t_axis(n)
        voice = np.sin(2 * np.pi * np.cumsum(f * p * (1 + 0.35 * np.exp(-w / 0.12)) + 5 * np.sin(2 * np.pi * (5.2 + i) * w)) / SR)
        place(x, saturate(voice, 1.6) * env_points(n, [(0, 0), (0.02, 1), (0.35, 0.45), (n, 0)]), samples(at + 0.05 * i), 0.26)
    rush = sweep_filter(pink(1.7, rng) + 0.4 * white(1.7, rng), np.geomspace(3000, 210, samples(1.7)), q=1.0) * env_points(1.7, [(0, 1), (0.2, 0.7), (1.7, 0)])
    place(x, rush, samples(at), 0.85)
    return reverb(saturate(x, 1.6), rng, 1.6, 0.45, wet=0.22, brightness=2600)


def rinne_door(rng, v):
    """A hole is turned open in the air: stone dragged round in a circle, water that rises to fill it and comes to rest."""
    p = vary(rng, 0.03)
    dur = 2.9
    x = np.zeros(samples(dur))
    d = 0.95
    t = t_axis(d)
    drag = bandpass(brown(d, rng), 90, 900) * (0.55 + 0.45 * np.abs(np.sin(2 * np.pi * (5 + 7 * t) * t))) * env_points(d, [(0, 0), (0.06, 0.8), (0.7, 1), (d, 0)])
    place(x, saturate(drag * 1.6, 2.2), 0, 0.85)
    place(x, sine(glide(38 * p, 82 * p, d)) * env_swell(d, 0.86, 1.8), 0, 0.9)
    water = sweep_filter(pink(1.2, rng), np.geomspace(260, 1900, samples(1.2)), q=2.2) * env_points(1.2, [(0, 0), (0.55, 1), (0.8, 0.5), (1.2, 0)])
    place(x, water, samples(0.35), 0.75)
    place(x, grains(1.5, rng, 26, lambda r: bubble(r.uniform(240, 900) * p, 0.10, r.uniform(1.4, 2.4), r.uniform(0.02, 0.05)) * r.uniform(0.2, 0.8),
                    density_env=lambda u: np.exp(-((u - 0.35) / 0.3) ** 2)), samples(0.5), 0.42)
    place(x, thump(118 * p, 44 * p, 0.5, 0.12), samples(0.84), 1.0)
    place(x, _bowl(165 * p, 2.0, rng, 0.02, 0.8), samples(0.84), 0.55)
    place(x, _bowl(247 * p, 1.8, rng, 0.02, 0.7), samples(0.94), 0.32)
    return reverb(x, rng, 2.0, 0.6, wet=0.26, brightness=3000)


def rinne_door_loop(rng, v):
    """It stands open (a seamless loop): still, deep water, a bowl's rim rubbed very slowly, air that comes from somewhere else."""
    dur = 6.0
    t = t_axis(dur)
    x = np.zeros_like(t)
    for f, a, beats in ((82.5, 0.5, 2), (123.5, 0.34, 3), (165, 0.20, 5), (247.5, 0.10, 4)):
        whole = round(f * dur) / dur
        x += a * np.sin(2 * np.pi * whole * t) * (0.62 + 0.38 * np.sin(2 * np.pi * (beats / dur) * t + beats))
    air = bandpass(pink(dur, rng, circular=True), 260, 1500, circular=True) * (0.5 + 0.5 * np.sin(2 * np.pi * (1 / dur) * t))
    deep = lowpass(brown(dur, rng, circular=True), 190, circular=True) * (0.7 + 0.3 * np.sin(2 * np.pi * (2 / dur) * t + 1))
    drops = grains(dur, rng, 1.1, lambda r: bubble(r.uniform(420, 980), 0.14, r.uniform(1.5, 2.2), 0.035) * r.uniform(0.2, 0.7), wrap=True)
    return loopify(x * 0.42 + air * 0.16 + deep * 0.55 + drops * 0.20)


def rinne_door_through(rng, v):
    """Somebody goes through the water: it closes over them, all sound is gone for a blink, and they are out."""
    p = vary(rng, 0.05)
    x = np.zeros(samples(1.1))
    place(x, sweep_filter(pink(0.26, rng) + 0.3 * white(0.26, rng), np.geomspace(2600, 280, samples(0.26)), q=1.7) * env_points(0.26, [(0, 0), (0.02, 1), (0.2, 0.7), (0.26, 0)]), 0, 0.95)
    place(x, thump(130 * p, 46 * p, 0.3, 0.07), samples(0.03), 1.0)
    place(x, sweep_filter(pink(0.45, rng) + 0.3 * white(0.45, rng), np.geomspace(320, 3300, samples(0.45)), q=1.5) * env_points(0.45, [(0, 0), (0.03, 0.9), (0.14, 0.5), (0.45, 0)]), samples(0.31), 0.7)
    for i in range(7):
        place(x, bubble(rng.uniform(380, 1300) * p, 0.09, rng.uniform(1.5, 2.6), rng.uniform(0.015, 0.035)), samples(0.33 + rng.uniform(0, 0.30)), rng.uniform(0.12, 0.3))
    place(x, _bowl(330 * p, 0.8, rng, 0.0, 0.24), samples(0.31), 0.18)
    return reverb(x, rng, 1.0, 0.35, wet=0.2, brightness=3600)


def rinne_door_shut(rng, v):
    """The iris turns shut: the water runs out of the round and one stone sits on another."""
    p = vary(rng, 0.03)
    dur = 1.9
    x = np.zeros(samples(dur))
    place(x, sweep_filter(pink(0.72, rng), np.geomspace(1700, 210, samples(0.72)), q=2.6) * env_points(0.72, [(0, 0), (0.05, 0.8), (0.6, 1), (0.72, 0)]), 0, 0.8)
    place(x, sine(glide(96 * p, 40 * p, 0.7)) * env_swell(0.7, 0.66, 1.6), 0, 0.8)
    at = 0.69
    place(x, modal([92 * p, 171 * p, 263 * p, 410 * p], [0.14, 0.09, 0.05, 0.03], [1, 0.7, 0.4, 0.25], 0.5, rng), samples(at), 1.1)
    place(x, crack(rng, 0.08, 160, 2200, 0.012), samples(at), 0.6)
    place(x, _bowl(110 * p, 1.2, rng, 0.0, 0.45), samples(at), 0.35)
    return reverb(x, rng, 1.6, 0.5, wet=0.24, brightness=2400)


# ---- the other paths of the wheel (0.57.0) ----

def _wood(rng, f=240.0, hard=1.0, long=0.16):
    """Dry, heavy wood on wood."""
    x = modal([f, f * 2.3, f * 3.9, f * 5.6], [0.055, 0.030, 0.016, 0.009], [1, 0.55, 0.32, 0.18], long, rng, 0.02)
    place(x, bandpass(white(0.03, rng) * env_ad(0.03, 0.0006, 0.006), 700, 5200), 0, 0.55 * hard)
    return x


def _plate(rng, f=880.0, long=0.5, damp=1.0):
    """A thick steel plate that is struck or falls shut."""
    return modal([f, f * 1.47, f * 2.09, f * 2.56, f * 3.41, f * 4.7], [v * damp for v in (0.12, 0.09, 0.07, 0.05, 0.035, 0.02)], [1, 0.7, 0.6, 0.42, 0.3, 0.2], long, rng, 0.03)


def _servo(rng, f0, f1, d):
    """Something that turns inside: a soft geared whine."""
    t = t_axis(d)
    f = f0 * (f1 / f0) ** (t / d)
    ph = 2 * np.pi * np.cumsum(f) / SR
    x = np.sin(ph) * 0.5 + np.sin(ph * 2.01) * 0.28 + np.sin(ph * 5.02) * 0.10 * (0.5 + 0.5 * np.sin(ph * 0.11))
    return bandpass(x + 0.25 * pink(d, rng), 180, 4200) * env_points(d, [(0, 0), (0.12 * d, 1), (0.8 * d, 0.85), (d, 0)])


def rinne_arms_out(rng, v):
    """Two knocks in the spine, then four arms swing out one behind the other, the heavy one last; four hands close."""
    p = vary(rng, 0.03)
    x = np.zeros(samples(1.9))
    for at, f in ((0.0, 190), (0.13, 165)):
        place(x, _wood(rng, f * p, 1.0), samples(at), 1.0)
    for i, (at, f, g) in enumerate(((0.22, 720, 0.7), (0.31, 660, 0.7), (0.47, 540, 0.8), (0.62, 390, 1.0))):
        d = 0.20 + 0.03 * i
        place(x, _servo(rng, 150 * p, 520 * p * (1 - 0.12 * i), d), samples(at), 0.55)
        place(x, sweep_filter(pink(d, rng), np.geomspace(500, 3200, samples(d)), q=1.4) * env_swell(d, d * 0.8, 2.0), samples(at), 0.35)
        place(x, _plate(rng, f * p, 0.5, 0.8), samples(at + d), 0.5 * g)
        place(x, thump(110 * p * (1 - 0.1 * i), 42 * p, 0.25, 0.06), samples(at + d), 0.9 * g)
    for i in range(4):
        place(x, _plate(rng, (1500 - 140 * i) * p, 0.12, 0.3), samples(1.02 + 0.075 * i), 0.30)
    place(x, _bowl(147 * p, 0.9, rng, 0.05, 0.4), samples(1.0), 0.22)
    return reverb(x, rng, 0.9, 0.3, wet=0.17, brightness=3600)


def rinne_arms_in(rng, v):
    """They fold away: the same the other way round, and quicker."""
    p = vary(rng, 0.03)
    x = np.zeros(samples(1.0))
    for i, (at, f) in enumerate(((0.0, 430), (0.07, 560), (0.14, 660), (0.21, 760))):
        place(x, _servo(rng, 480 * p, 140 * p, 0.17), samples(at), 0.5)
        place(x, _plate(rng, f * p, 0.35, 0.5), samples(at + 0.17), 0.42)
        place(x, _wood(rng, (210 + 20 * i) * p, 0.8, 0.12), samples(at + 0.17), 0.5)
    place(x, thump(120 * p, 48 * p, 0.25, 0.06), samples(0.42), 0.9)
    return reverb(x, rng, 0.7, 0.22, wet=0.15, brightness=3400)


def rinne_arm_hit(rng, v):
    """A metal fist arrives behind yours."""
    p = vary(rng, 0.09)
    x = np.zeros(samples(0.5))
    place(x, thump(170 * p, 46 * p, 0.22, 0.05), 0, 1.4)
    place(x, saturate(bandpass(white(0.05, rng), 500, 5200) * env_ad(0.05, 0.0006, 0.010), 2.4), 0, 0.8)
    place(x, _plate(rng, rng.uniform(420, 640) * p, 0.4, 0.55), samples(0.004), 0.42)
    return reverb(saturate(x, 1.5), rng, 0.5, 0.16, wet=0.12, brightness=3600)


def rinne_arm_catch(rng, v):
    """A blade is caught out of the air by a hand that nobody told to."""
    p = vary(rng, 0.05)
    x = np.zeros(samples(1.0))
    place(x, _servo(rng, 300 * p, 900 * p, 0.09), 0, 0.5)
    place(x, _plate(rng, 1180 * p, 0.8, 1.7), samples(0.06), 0.7)
    place(x, modal([2650 * p, 4100 * p, 6300 * p], [0.20, 0.12, 0.07], [1, 0.6, 0.4], 0.6, rng, 0.01), samples(0.06), 0.25)
    place(x, thump(150 * p, 60 * p, 0.2, 0.045), samples(0.06), 0.9)
    return reverb(x, rng, 0.8, 0.25, wet=0.17, brightness=5200)


def rinne_arm_break(rng, v):
    """One of them is torn off."""
    p = vary(rng, 0.06)
    x = np.zeros(samples(1.3))
    place(x, thump(130 * p, 38 * p, 0.35, 0.09), 0, 1.4)
    place(x, saturate(bandpass(white(0.22, rng), 300, 7000) * env_ad(0.22, 0.001, 0.045), 2.6), 0, 0.8)
    place(x, _servo(rng, 900 * p, 90 * p, 0.6), samples(0.03), 0.6)
    for i in range(7):
        place(x, _plate(rng, rng.uniform(500, 2400) * p, 0.3, 0.6), samples(0.05 + rng.uniform(0, 0.75)), rng.uniform(0.12, 0.4))
    return reverb(saturate(x, 1.5), rng, 0.8, 0.28, wet=0.17, brightness=4200)


def rinne_cannon_charge(rng, v):
    """Four barrels turn, faster and faster, and rings slide down them (three seconds)."""
    dur = 3.3
    t = t_axis(dur)
    x = np.zeros(samples(dur))
    place(x, _servo(rng, 60, 980, dur) * env_points(dur, [(0, 0), (0.3, 0.5), (3.0, 1), (dur, 0)]), 0, 0.55)
    place(x, sine(glide(42, 118, dur)) * env_points(dur, [(0, 0), (0.6, 0.6), (3.0, 1), (dur, 0)]), 0, 0.9)
    at, gap = 0.12, 0.42
    while at < 3.02:  # each ring that slides home clicks, closer and closer together
        place(x, _plate(rng, 700 + 420 * at, 0.14, 0.32), samples(at), 0.18 + 0.10 * at)
        at += gap
        gap = max(0.045, gap * 0.86)
    air = sweep_filter(pink(dur, rng), np.geomspace(260, 5200, samples(dur)), q=1.8) * env_points(dur, [(0, 0), (2.9, 0.9), (3.05, 1), (dur, 0)])
    place(x, air * (0.75 + 0.25 * np.sin(2 * np.pi * (4 + 9 * t) * t)), 0, 0.5)
    return reverb(x, rng, 0.7, 0.2, wet=0.12, brightness=5200)


def rinne_cannon_shot(rng, v):
    p = vary(rng, 0.05)
    x = np.zeros(samples(1.5))
    place(x, thump(190 * p, 32 * p, 0.55, 0.13), 0, 1.7)
    place(x, saturate(lowpass(white(0.22, rng), 7000) * env_ad(0.22, 0.0006, 0.035), 3.0), 0, 1.0)
    place(x, sweep_filter(white(0.8, rng), np.geomspace(5200, 320, samples(0.8)), q=1.3) * env_ad(0.8, 0.002, 0.16), 0, 0.65)
    place(x, _plate(rng, 360 * p, 0.7, 1.4), samples(0.01), 0.35)
    place(x, _servo(rng, 760 * p, 120 * p, 0.5), samples(0.12), 0.25)
    return reverb(saturate(x, 1.7), rng, 1.5, 0.42, wet=0.22, brightness=3000)


def rinne_cannon_beam(rng, v):
    """Everything the four barrels have, for two and a half seconds."""
    dur = 3.6
    t = t_axis(dur)
    x = np.zeros(samples(dur))
    env = env_points(dur, [(0, 0), (0.01, 1), (0.3, 0.8), (2.5, 0.85), (2.75, 0.18), (dur, 0)])
    place(x, thump(150, 28, 0.9, 0.22), 0, 1.7)
    place(x, saturate(white(0.3, rng) * env_ad(0.3, 0.0006, 0.06), 3.0), 0, 0.9)
    f = 58 + 3 * np.sin(2 * np.pi * 5.3 * t)
    ph = 2 * np.pi * np.cumsum(f) / SR
    core = np.sign(np.sin(ph)) * 0.35 + np.sin(ph * 2) * 0.5 + np.sin(ph * 3.01) * 0.3 + np.sin(ph * 7.02) * 0.12
    place(x, lowpass(saturate(core * (0.8 + 0.2 * np.sin(2 * np.pi * 23 * t)), 1.8), 2600) * env, 0, 0.9)
    place(x, bandpass(white(dur, rng), 900, 8500) * (0.6 + 0.4 * np.abs(smooth_random(dur, rng, 30))) * env, 0, 0.45)
    place(x, lowpass(brown(dur, rng), 220) * env, 0, 1.2)
    stones = grains(2.6, rng, 18, lambda r: crack(r, 0.12, 90, 1500, 0.025) * r.uniform(0.2, 0.9))
    place(x, stones, samples(0.25), 0.45)
    place(x, _servo(rng, 900, 110, 0.8), samples(2.6), 0.3)
    return reverb(saturate(x, 1.5), rng, 1.8, 0.5, wet=0.2, brightness=3200)


def rinne_beast_call(rng, v):
    """The floor turns to still water: one drop, and something large rises out of it, dry."""
    p = vary(rng, 0.04)
    dur = 2.4
    x = np.zeros(samples(dur))
    place(x, sine(glide(480 * p, 1180 * p, 0.09)) * env_ad(0.09, 0.004, 0.03), 0, 0.9)
    rise = sweep_filter(pink(1.3, rng), np.geomspace(170, 1500, samples(1.3)), q=1.8) * env_points(1.3, [(0, 0), (0.8, 1), (1.3, 0)])
    place(x, rise, samples(0.22), 0.9)
    place(x, sine(glide(36 * p, 74 * p, 1.1)) * env_swell(1.1, 1.0, 1.8), samples(0.15), 1.1)
    place(x, grains(1.5, rng, 24, lambda r: bubble(r.uniform(180, 760) * p, 0.12, r.uniform(1.4, 2.4), r.uniform(0.02, 0.06)) * r.uniform(0.2, 0.9)), samples(0.4), 0.45)
    place(x, thump(96 * p, 34 * p, 0.6, 0.15), samples(1.22), 1.5)
    place(x, _bowl(131 * p, 1.1, rng, 0.02, 0.5), samples(1.2), 0.3)
    return reverb(x, rng, 1.9, 0.55, wet=0.26, brightness=3000)


def rinne_beast_voice(rng, v):
    """A deep animal voice (each kind plays it at its own pitch)."""
    p = vary(rng, 0.06)
    d = [0.9, 1.1, 0.7, 1.3][v % 4]
    t = t_axis(d)
    f = 92 * p * (1 + 0.45 * np.exp(-t / 0.08)) * (1 - 0.35 * t / d) * (1 + 0.05 * smooth_random(d, rng, 26))
    ph = 2 * np.pi * np.cumsum(f) / SR
    throat = sum(np.sin(ph * k + k) / k ** 0.8 for k in range(1, 22))
    rough = throat * (0.62 + 0.38 * np.sin(2 * np.pi * (31 + 5 * smooth_random(d, rng, 5)) * t))
    env = env_points(d, [(0, 0), (0.05, 1), (0.55 * d, 0.8), (d, 0)])
    x = bandpass(rough, 90, 900) + 0.8 * bandpass(rough, 900, 1700) * 0.6 + 0.35 * bandpass(rough, 2300, 3300)
    x = saturate(x * env * 0.5, 2.6) + 0.30 * bandpass(pink(d, rng), 300, 2800) * env
    return reverb(x, rng, 0.8, 0.26, wet=0.15, brightness=3200)


def rinne_beast_split(rng, v):
    """One body comes apart into two."""
    p = vary(rng, 0.05)
    x = np.zeros(samples(0.9))
    place(x, sweep_filter(pink(0.35, rng), np.geomspace(300, 2600, samples(0.35)), q=2.6) * env_points(0.35, [(0, 0), (0.25, 1), (0.35, 0)]), 0, 0.9)
    place(x, thump(140 * p, 50 * p, 0.3, 0.07), samples(0.27), 1.1)
    for i in range(5):
        place(x, bubble(rng.uniform(200, 600) * p, 0.10, rng.uniform(1.4, 2.2), 0.03), samples(0.25 + rng.uniform(0, 0.25)), 0.35)
    return reverb(x, rng, 0.7, 0.22, wet=0.16, brightness=3000)


def rinne_brush(rng, v):
    """One stroke of a wet brush on paper."""
    d = [0.42, 0.55, 0.36, 0.62][v % 4]
    t = t_axis(d)
    hiss = bandpass(white(d, rng), 1500, 7200) * (0.6 + 0.4 * np.abs(smooth_random(d, rng, 45)))
    body = bandpass(pink(d, rng), 260, 1300)
    x = (hiss * 0.5 + body * 0.8) * env_points(d, [(0, 0), (0.03, 1), (0.5 * d, 0.55), (0.8 * d, 0.8), (d, 0)])
    place(x, bubble(520, 0.05, 1.3, 0.012), 0, 0.12)
    return reverb(x, rng, 0.5, 0.15, wet=0.12, brightness=5200)


def rinne_heart(rng, v):
    """Their heart, not yours."""
    p = vary(rng, 0.02)
    x = np.zeros(samples(0.75))
    place(x, thump(74 * p, 38 * p, 0.26, 0.07), 0, 1.4)
    place(x, thump(88 * p, 46 * p, 0.22, 0.05), samples(0.21), 0.9)
    return lowpass(x, 420)


def rinne_soul(rng, v):
    """A soul leaves: a cloth drawn out of water, slowly, and one voice that isn't there any more."""
    p = vary(rng, 0.03)
    dur = 3.0
    t = t_axis(dur)
    x = np.zeros(samples(dur))
    env = env_points(dur, [(0, 0), (0.5, 0.6), (1.7, 1), (2.1, 0.4), (dur, 0)])
    for i, f in enumerate((311, 370, 466, 622)):
        w = f * p * (1 + 0.05 * t / dur) * (1 + 0.012 * np.sin(2 * np.pi * (4.3 + 0.7 * i) * t))
        ph = 2 * np.pi * np.cumsum(w) / SR
        place(x, (np.sin(ph) + 0.3 * np.sin(2 * ph)) * env, 0, 0.20 - 0.03 * i)
    breath = bandpass(pink(dur, rng), 500, 3000) * (0.7 + 0.3 * smooth_random(dur, rng, 7)) * env
    place(x, breath, 0, 0.75)
    place(x, sine(glide(60, 34, 1.0)) * env_ad(1.0, 0.02, 0.35), samples(1.9), 1.0)
    return reverb(x, rng, 2.4, 0.8, wet=0.36, brightness=3600)


def _temple_bell(rng, seconds, f=98.0, slow=1.0):
    """A great temple bell: a beam of wood on bronze, the crowd of high voices that are gone at once, the strike note, and then for a long time the hum an
    octave under it, which comes and goes like breathing."""
    t = t_axis(seconds)
    x = np.zeros(samples(seconds))
    # (ratio, loud, how long, beats a second): bronze isn't round, so every voice is two that nearly agree
    for k, a, d, beat in ((0.50, 0.42, 7.0, 0.55), (1.0, 0.80, 4.6, 0.9), (1.19, 0.42, 2.8, 1.3), (1.51, 0.40, 2.2, 1.7), (2.0, 0.95, 3.4, 1.1), (2.52, 0.50, 1.8, 2.3), (2.68, 0.38, 1.4, 2.9),
                          (3.03, 0.48, 1.5, 1.9), (4.16, 0.36, 0.9, 3.1), (5.44, 0.28, 0.55, 3.7), (6.83, 0.22, 0.36, 4.4), (8.7, 0.17, 0.22, 5.0), (11.3, 0.13, 0.13, 6.0)):
        ph = rng.uniform(0, 6.28)
        pair = np.sin(2 * np.pi * (f * k - beat / 2) * t + ph) + 0.72 * np.sin(2 * np.pi * (f * k + beat / 2) * t + ph)
        x += a * 0.58 * pair * np.exp(-t / (d * slow))
    x *= 1 - np.exp(-t / 0.0025)
    place(x, modal([210, 340, 520], [0.07, 0.045, 0.03], [1, 0.7, 0.4], 0.3, rng, 0.02), 0, 0.9) # the beam
    place(x, lowpass(white(0.05, rng) * env_ad(0.05, 0.0006, 0.009), 3400), 0, 1.0)
    place(x, thump(118, 47, 0.5, 0.11), 0, 1.4)
    return x


def _skin(rng, f, seconds, hard):
    """A drum as wide as a man is tall: the skin, the barrel under it, the stick."""
    x = modal([f, f * 1.59, f * 2.14, f * 2.65, f * 3.5], [0.62, 0.30, 0.20, 0.13, 0.07], [1, 0.6, 0.42, 0.28, 0.16], seconds, rng, 0.02)
    place(x, thump(f * 2.6, f * 0.93, 0.6, 0.12), 0, 1.5)
    place(x, sine(glide(f * 0.62, f * 0.5, 0.9)) * env_ad(0.9, 0.006, 0.30), 0, 0.8)
    place(x, bandpass(white(0.03, rng) * env_ad(0.03, 0.0005, 0.006), 300, 3800), 0, hard)
    return x


def rinne_drum(rng, v):
    """One blow, from the shoulder, in a valley."""
    x = saturate(_skin(rng, 62 * vary(rng, 0.025), 2.2, 0.8), 1.9)
    return reverb(body(x, 1.0), rng, 2.4, 0.75, wet=0.30, brightness=1900)


def rinne_drum_small(rng, v):
    """The other hand, with less in it."""
    x = saturate(_skin(rng, 84 * vary(rng, 0.03), 1.2, 0.55), 1.5)
    return reverb(body(x, 0.8), rng, 1.8, 0.55, wet=0.26, brightness=1900)


def rinne_voice(rng, v):
    """A seamless loop: one man's voice, very low, on five notes, from the bottom of the throat. No words."""
    dur = 18.0
    n = samples(dur)
    t = np.arange(n) / SR
    # the tune (seconds, Hz): D, up to F, down through E, D, the C under it, D again
    knots = [(0, 73.4), (4.6, 73.4), (5.2, 87.3), (8.0, 87.3), (8.4, 82.4), (9.3, 82.4), (9.8, 73.4), (12.8, 73.4), (13.5, 65.4), (16.6, 65.4), (17.4, 73.4), (dur, 73.4)]
    f = np.exp(np.interp(t, [k[0] for k in knots], [np.log(k[1]) for k in knots]))
    f = f * (1 + 0.006 * np.sin(2 * np.pi * round(4.4 * dur) / dur * t) * (0.6 + 0.4 * smooth_random(dur, rng, 0.4, circular=True)) + 0.0035 * smooth_random(dur, rng, 6, circular=True))
    turns = np.sum(f) / SR
    f *= 2 * round(turns / 2) / turns # whole turns, and an even number of them for the voice under the voice: no seam
    ph = 2 * np.pi * np.cumsum(f) / SR
    # the mouth: from "oo" to "oh", and once wide open
    wide = np.interp(t, [0, 3.0, 5.4, 7.4, 9.6, 12.0, 14.2, 16.4, dur], [0.1, 0.45, 1.0, 0.75, 0.35, 0.15, 0.5, 0.35, 0.1])
    f1, f2, f3 = 310 + 330 * wide, 640 + 420 * wide, 2300 + 280 * wide
    loud = np.interp(t, [0, 1.2, 4.4, 5.4, 7.8, 8.6, 11.8, 12.8, 13.8, 16.2, 17.2, dur], [0.35, 0.8, 0.75, 1.0, 0.85, 0.7, 0.75, 0.45, 0.8, 0.7, 0.35, 0.35])
    def mouth(h):
        return 1.0 / (1 + ((h - f1) / 85) ** 2) + 0.52 / (1 + ((h - f2) / 105) ** 2) + 0.16 / (1 + ((h - f3) / 170) ** 2) + 0.13
    x = np.zeros(n)
    for k in range(1, 44):
        x += np.sin(k * ph) * mouth(k * f) * k ** -0.75
    for k in (1, 3, 5, 7, 9, 11, 13): # the growl: half as high, only while the mouth is wide
        x += np.sin(k * ph / 2) * mouth(k * f / 2) * k ** -0.6 * 0.55 * wide
    breath = bandpass(pink(dur, rng, circular=True), 250, 2400, circular=True)
    x = norm(x, 0) * loud + 0.05 * breath * loud
    return reverb(saturate(x, 1.5), rng, 3.6, 1.2, wet=0.46, brightness=1700, circular=True)


def rinne_bell_strike(rng, v):
    x = _temple_bell(rng, 9.0, 98.0 * vary(rng, 0.008))
    return reverb(saturate(x * 0.75, 1.5), rng, 3.2, 1.0, wet=0.28, brightness=3400)


def rinne_bell_lower(rng, v):
    """It is let down from very high: three soft knocks, then air pushed out from under it."""
    x = np.zeros(samples(1.9))
    for i in range(3):
        place(x, _wood(rng, 310 - 20 * i, 0.5, 0.14), samples(0.16 * i), 0.55)
    d = 0.75
    place(x, sweep_filter(pink(d, rng), np.geomspace(1400, 160, samples(d)), q=1.5) * env_swell(d, 0.70, 2.4), samples(0.62), 1.1)
    place(x, sine(glide(92, 33, d)) * env_swell(d, 0.72, 1.7), samples(0.62), 1.1)
    place(x, thump(80, 28, 0.5, 0.13), samples(1.34), 1.5)
    place(x, lowpass(brown(0.45, rng), 420) * env_ad(0.45, 0.004, 0.12), samples(1.35), 0.8)
    return reverb(x, rng, 1.2, 0.35, wet=0.18, brightness=2400)


def rinne_bell_break(rng, v):
    """Bronze gives way: a crack, and pieces that still ring as they land."""
    p = vary(rng, 0.03)
    x = np.zeros(samples(3.4))
    place(x, saturate(white(0.16, rng) * env_ad(0.16, 0.0006, 0.03), 3.0), 0, 1.0)
    place(x, thump(150, 32, 0.6, 0.14), 0, 1.6)
    short = _temple_bell(rng, 1.1, 68 * p, 0.12)
    place(x, short, 0, 0.7)
    for i in range(11):
        f = rng.uniform(210, 1500) * p
        place(x, modal([f, f * 1.9, f * 2.7, f * 4.1], [0.5, 0.3, 0.2, 0.1], [1, 0.6, 0.4, 0.25], 1.1, rng, 0.02), samples(0.12 + rng.uniform(0, 1.5) ** 1.1), rng.uniform(0.10, 0.34))
    return reverb(saturate(x, 1.4), rng, 1.8, 0.5, wet=0.2, brightness=4200)


def rinne_bell_mend(rng, v):
    """The bell rings backwards: from the thin line up to the clean strike, and there it is warm."""
    dur = 3.6
    back = _temple_bell(rng, dur, 82.4, 0.55)[::-1].copy()
    x = back * env_points(dur, [(0, 0), (0.4, 0.25), (3.3, 1), (dur, 1)])
    out = np.zeros(samples(6.0))
    place(out, x, 0, 0.8)
    for i, f in enumerate((164.8, 247, 329.6, 415.3, 494)):
        place(out, _bowl(f, 2.4, rng, 0.03, 0.9), samples(dur - 0.02 + 0.03 * i), 0.5 - 0.07 * i)
    return reverb(out, rng, 2.6, 0.8, wet=0.28, brightness=4200)


def rinne_rod(rng, v):
    """A black rod grows out of a palm like ice, and goes in."""
    p = vary(rng, 0.06)
    x = np.zeros(samples(0.7))
    for i in range(7):
        place(x, crack(rng, 0.03, 1800, 9000, 0.004), samples(0.012 * i + rng.uniform(0, 0.012)), 0.22 + 0.05 * i)
    place(x, sweep_filter(white(0.10, rng), np.geomspace(900, 7200, samples(0.10)), q=2.0) * env_swell(0.10, 0.09, 2), samples(0.06), 0.5)
    place(x, modal([1310 * p, 2090 * p, 3370 * p, 5200 * p], [0.12, 0.08, 0.05, 0.03], [1, 0.7, 0.4, 0.3], 0.45, rng, 0.02), samples(0.16), 0.4)
    place(x, thump(170 * p, 60 * p, 0.16, 0.035), samples(0.16), 1.1)
    return reverb(x, rng, 0.7, 0.22, wet=0.16, brightness=6200)


def rinne_bodies(rng, v):
    """Somebody stands up who was dead: a chain drawn tight, earth, and an in-breath."""
    p = vary(rng, 0.04)
    x = np.zeros(samples(2.6))
    for i in range(12):
        place(x, _plate(rng, rng.uniform(1300, 2600) * p, 0.12, 0.35), samples(0.05 * i + rng.uniform(0, 0.02)), 0.12 + 0.012 * i)
    place(x, lowpass(brown(1.4, rng), 500) * env_points(1.4, [(0, 0), (0.7, 1), (1.4, 0)]), samples(0.2), 1.0)
    d = 1.0
    place(x, sweep_filter(pink(d, rng), np.geomspace(420, 1900, samples(d)), q=2.4) * env_swell(d, 0.85, 1.5), samples(1.1), 0.75)
    place(x, thump(70, 32, 0.5, 0.13), samples(1.0), 1.0)
    return reverb(x, rng, 1.6, 0.5, wet=0.24, brightness=3000)


def rinne_husk(rng, v):
    """Something forty blocks high stirs under the land: roots, a chain, a breath in that lasts too long."""
    dur = 9.0
    x = np.zeros(samples(dur))
    t = t_axis(dur)
    place(x, sine(glide(24, 38, dur)) * env_points(dur, [(0, 0), (1.5, 0.8), (7.5, 1), (dur, 0)]) * (0.75 + 0.25 * np.sin(2 * np.pi * 2.3 * t)), 0, 1.3)
    place(x, lowpass(brown(6.0, rng), 380) * env_points(6.0, [(0, 0), (1.8, 1), (4.5, 0.7), (6, 0)]) * (0.5 + 0.5 * np.abs(smooth_random(6.0, rng, 9))), samples(0.4), 1.3)
    place(x, grains(4.2, rng, 14, lambda r: crack(r, 0.16, 70, 900, 0.04) * r.uniform(0.3, 1.0)), samples(1.2), 0.7)
    for i in range(26):
        place(x, _plate(rng, rng.uniform(260, 520), 0.35, 0.8), samples(0.1 + 0.07 * i + rng.uniform(0, 0.03)), 0.13)
    for at in (3.4, 4.6):
        place(x, thump(62, 22, 1.0, 0.28), samples(at), 1.8)
        place(x, crack(rng, 0.3, 60, 1200, 0.06), samples(at), 0.7)
    d = 3.0
    place(x, sweep_filter(pink(d, rng), np.geomspace(170, 760, samples(d)), q=1.7) * env_points(d, [(0, 0), (0.6, 0.6), (2.6, 1), (d, 0)]), samples(5.8), 1.1)
    return reverb(body(saturate(x, 1.5), 2.2), rng, 2.8, 0.9, wet=0.28, brightness=2000)


def rinne_husk_step(rng, v):
    """Its hand comes down on the land."""
    p = vary(rng, 0.05)
    x = np.zeros(samples(2.6))
    place(x, thump(66 * p, 21 * p, 1.2, 0.32), 0, 1.9)
    place(x, saturate(lowpass(white(0.4, rng), 900) * env_ad(0.4, 0.002, 0.09), 2.2), 0, 1.0)
    place(x, grains(1.6, rng, 16, lambda r: crack(r, 0.12, 80, 1300, 0.03) * r.uniform(0.2, 0.9), density_env=lambda u: np.exp(-u * 3)), samples(0.05), 0.7)
    return reverb(body(saturate(x, 1.5), 1.6), rng, 2.2, 0.7, wet=0.25, brightness=1800)


def rinne_return(rng, v):
    """Rung once over a village: the strike goes down into the ground, and small voices come up."""
    dur = 7.5
    x = np.zeros(samples(dur))
    place(x, _temple_bell(rng, 6.0, 65.4, 0.8), 0, 0.8)
    for i in range(22):
        f = float(rng.choice([523.3, 587.3, 659.3, 784.0, 880.0, 1046.5]))
        place(x, _bowl(f, 1.2, rng, 0.02, 0.35), samples(1.6 + 4.6 * (i / 22.0) + rng.uniform(0, 0.15)), 0.07 + 0.05 * rng.uniform())
    d = 5.0
    choir = np.zeros(samples(d))
    w = t_axis(d)
    for f in (130.8, 196, 261.6, 329.6):
        choir += np.sin(2 * np.pi * f * w * (1 + 0.0015 * np.sin(2 * np.pi * 4.7 * w))) * (0.7 + 0.3 * np.sin(2 * np.pi * 0.7 * w + f))
    place(x, lowpass(choir, 1500) * env_points(d, [(0, 0), (2.2, 1), (3.6, 0.8), (d, 0)]), samples(1.8), 0.16)
    return reverb(x, rng, 3.0, 1.0, wet=0.34, brightness=4200)


def rinne_unseen(rng, v):
    """The blow of somebody who isn't there: out of nothing, and too close."""
    p = vary(rng, 0.06)
    x = np.zeros(samples(0.8))
    place(x, sweep_filter(pink(0.10, rng), np.geomspace(300, 2600, samples(0.10)), q=2.0) * env_swell(0.10, 0.095, 3), 0, 0.5)
    place(x, thump(160 * p, 30 * p, 0.4, 0.09), samples(0.09), 1.7)
    place(x, saturate(bandpass(white(0.05, rng), 300, 3600) * env_ad(0.05, 0.0006, 0.012), 2.6), samples(0.09), 0.8)
    place(x, _bowl(92 * p, 0.6, rng, 0, 0.2), samples(0.09), 0.35)
    return reverb(x, rng, 1.0, 0.3, wet=0.2, brightness=2200)


def rinne_shades(rng, v):
    """They step out of you: four breaths that are not yours."""
    x = np.zeros(samples(1.8))
    for i in range(4):
        d = 0.55
        place(x, sweep_filter(pink(d, rng), np.geomspace(900 - 120 * i, 260, samples(d)), q=2.6) * env_swell(d, 0.18, 1.4, 0.3), samples(0.14 * i), 0.7)
        place(x, sine(glide(70 - 6 * i, 44, 0.4)) * env_ad(0.4, 0.01, 0.12), samples(0.14 * i + 0.05), 0.6)
    place(x, _bowl(110, 1.4, rng, 0.05, 0.5), samples(0.1), 0.25)
    return reverb(x, rng, 1.8, 0.6, wet=0.32, brightness=2400)


def rinne_star_tone(rng, v):
    """It is still far away: a low tone that only ever rises."""
    dur = 6.0
    t = t_axis(dur)
    f = 38 * (4.2 ** ((t / dur) ** 2.2))
    ph = 2 * np.pi * np.cumsum(f) / SR
    x = (np.sin(ph) + 0.5 * np.sin(ph * 1.503) + 0.25 * np.sin(ph * 2.01)) * env_points(dur, [(0, 0), (3.0, 0.4), (5.8, 1), (dur, 0)])
    x += sweep_filter(pink(dur, rng), np.geomspace(140, 2600, samples(dur)), q=1.3) * env_points(dur, [(0, 0), (3.5, 0.3), (5.8, 1), (dur, 0)]) * 0.8
    return reverb(saturate(x, 1.3), rng, 1.4, 0.4, wet=0.18, brightness=2600)


def rinne_star_blast(rng, v):
    """And then the sound of it arrives."""
    dur = 8.0
    x = np.zeros(samples(dur))
    place(x, saturate(white(0.5, rng) * env_ad(0.5, 0.001, 0.09), 3.0), 0, 1.1)
    place(x, thump(90, 18, 2.0, 0.55), 0, 2.2)
    place(x, lowpass(brown(6.5, rng), 420) * env_points(6.5, [(0, 1), (0.8, 0.8), (3.5, 0.45), (6.5, 0)]) * (0.6 + 0.4 * np.abs(smooth_random(6.5, rng, 7))), 0, 1.7)
    place(x, grains(5.0, rng, 18, lambda r: crack(r, 0.18, 60, 1600, 0.05) * r.uniform(0.2, 1.0), density_env=lambda u: np.exp(-u * 1.8)), samples(0.15), 0.7)
    place(x, grains(1.6, rng, 26, lambda r: modal([r.uniform(2200, 6500)], [0.05], [1], 0.15, r) * r.uniform(0.1, 0.4), density_env=lambda u: np.exp(-u * 3)), samples(0.12), 0.35)
    return reverb(body(saturate(x, 1.8), 1.0), rng, 3.0, 1.0, wet=0.28, brightness=2200)


SOUNDS = {
    "seal.clap": (seal_clap, 4, -4.0, False),
    "seal.complete": (seal_complete, 3, -3.0, False),
    "chakra.charge": (chakra_charge, 2, -6.0, True),
    "chakra.release": (chakra_release, 3, -1.0, False),
    "combat.hit_light": (hit_light, 4, -1.5, False),
    "combat.hit_heavy": (hit_heavy, 4, -1.0, False),
    "combat.guard": (guard, 3, -2.0, False),
    "combat.parry": (parry, 3, -1.5, False),
    "combat.just_frame": (just_frame, 2, -2.0, False),
    "combat.posture_break": (posture_break, 3, -1.0, False),
    "combat.swing_light": (swing_light, 4, -4.0, False),
    "combat.swing_heavy": (swing_heavy, 3, -3.0, False),
    "combat.body_thud": (body_thud, 3, -1.5, False),
    "combat.wall_splat": (wall_splat, 3, -1.0, False),
    "impact.echo": (impact_echo, 3, -4.0, False),
    "impact.ground": (impact_ground, 3, -2.0, False),
    "impact.frame": (impact_frame, 2, -3.0, False),
    "power.rise": (power_rise, 2, -3.0, False),
    "power.burst": (power_burst, 3, -1.0, False),
    "power.exhale": (power_exhale, 3, -3.0, False),
    "fist.palm": (palm, 4, -2.0, False),
    "fist.palm_heavy": (palm_heavy, 3, -1.0, False),
    "fist.gate_shut": (fist_gate, 3, -2.0, False),
    "fist.last_point": (fist_last, 2, -1.5, False),
    "fist.trigram_full": (fist_trigram, 2, -4.0, False),
    "fist.field": (fist_field, 2, -2.0, False),
    "fist.rotation": (fist_rotation, 3, -2.0, False),
    "fist.blades": (fist_blades, 4, -5.0, False),
    "fist.lions": (fist_lions, 2, -1.5, False),
    "fist.lion_bite": (fist_bite, 3, -1.5, False),
    "fist.gentle_gate": (fist_gentle_gate, 3, -3.0, False),
    "eye.sun_wakes": (sun_wakes, 2, -1.0, False),
    "eye.seal_closes": (seal_closes, 2, -1.5, False),
    "eye.seal_opens": (seal_opens, 2, -2.5, False),
    "weapon.throw": (weapon_throw, 4, -4.0, False),
    "weapon.impact": (weapon_impact, 4, -2.0, False),
    "weapon.clash": (weapon_clash, 3, -1.5, False),
    "weapon.draw": (weapon_draw, 3, -5.0, False),
    "weapon.sheathe": (weapon_sheathe, 3, -7.0, False),
    "weapon.draw_big": (weapon_draw_big, 2, -4.0, False),
    "weapon.swing_blade": (weapon_swing_blade, 4, -4.0, False),
    "weapon.swing_big": (weapon_swing_big, 3, -2.0, False),
    "weapon.swing_pole": (weapon_swing_pole, 3, -4.0, False),
    "weapon.swing_chain": (weapon_swing_chain, 3, -4.0, False),
    "weapon.cut": (weapon_cut, 4, -2.0, False),
    "weapon.cut_deep": (weapon_cut_deep, 3, -1.0, False),
    "weapon.hit_big": (weapon_hit_big, 3, -0.5, False),
    "weapon.hit_wood": (weapon_hit_wood, 4, -1.5, False),
    "weapon.stab": (weapon_stab, 3, -2.0, False),
    "weapon.fan_gust": (weapon_fan_gust, 2, -1.5, False),
    "weapon.bow": (weapon_bow, 3, -2.5, False),
    "weapon.gun": (weapon_gun, 2, -0.8, False),
    "weapon.smoke": (weapon_smoke, 2, -3.0, False),
    "weapon.flash": (weapon_flash, 2, -1.5, False),
    "weapon.bell": (weapon_bell, 2, -7.0, False),
    "weapon.forge": (weapon_forge, 4, -2.0, False),
    "weapon.quench": (weapon_quench, 2, -4.0, False),
    "weapon.shark_purr": (shark_purr, 2, -5.0, False),
    "weapon.shark_growl": (shark_growl, 2, -2.5, False),
    "weapon.shark_eat": (shark_eat, 3, -3.0, False),
    "nature.fire_roar": (fire_roar, 3, -1.5, False),
    "nature.fire_crackle": (fire_crackle, 3, -3.0, False),
    "nature.fire_burst": (fire_burst, 3, -1.0, False),
    "nature.water_surge": (water_surge, 3, -1.5, False),
    "nature.water_splash": (water_splash, 3, -1.5, False),
    "nature.lightning_crackle": (lightning_crackle, 2, -4.0, True),
    "nature.lightning_snap": (lightning_snap, 4, -1.0, False),
    "nature.wind_gust": (wind_gust, 3, -2.0, False),
    "nature.wind_whistle": (wind_whistle, 3, -2.0, False),
    "nature.earth_rumble": (earth_rumble, 3, -1.5, False),
    "nature.earth_crack": (earth_crack, 3, -1.0, False),
    "nature.ice_shatter": (ice_shatter, 3, -2.0, False),
    "nature.lava_hiss": (lava_hiss, 3, -2.0, False),
    "nature.boil_steam": (boil_steam, 3, -2.0, False),
    "nature.storm_hum": (storm_hum, 2, -3.0, True),
    "nature.explosion_boom": (explosion_boom, 3, -0.8, False),
    "nature.scorch_sizzle": (scorch_sizzle, 3, -3.0, False),
    "nature.dust_hum": (dust_hum, 2, -2.5, False),
    "nature.magnet_hiss": (magnet_hiss, 3, -2.5, False),
    "nature.wood_creak": (wood_creak, 3, -2.0, False),
    "nature.wood_burst": (wood_burst, 3, -1.0, False),
    "nature.yin_swell": (yin_swell, 2, -2.0, False),
    "nature.yang_swell": (yang_swell, 2, -2.5, False),
    "nature.medical_chime": (medical_chime, 3, -4.0, False),
    "big.impact": (big_impact, 3, -0.5, False),
    "big.genjutsu": (big_genjutsu, 2, -2.5, False),
    "big.cloak": (big_cloak, 2, -1.0, False),
    "big.sharingan": (big_sharingan, 2, -2.5, False),
    "eye.open": (eye_open, 2, -5.0, False),
    "eye.close": (eye_close, 2, -8.0, False),
    "eye.mangekyo": (eye_mangekyo, 2, -2.0, False),
    "eye.black_fire": (eye_black_fire, 2, -1.5, False),
    "eye.clock": (eye_clock, 2, -2.5, False),
    "eye.cord": (eye_cord, 2, -4.0, False),
    "eye.gravity": (eye_gravity, 2, -1.5, False),
    "rinne.drop": (rinne_drop, 2, -6.0, False),
    "rinne.bowl": (rinne_bowl, 2, -5.0, False),
    "rinne.open": (rinne_open, 2, -2.0, False),
    "rinne.turn": (rinne_turn, 3, -7.0, False),
    "rinne.push": (rinne_push, 3, -1.5, False),
    "rinne.great_push": (rinne_great_push, 2, -0.8, False),
    "rinne.pull": (rinne_pull, 3, -2.5, False),
    "rinne.moon": (rinne_moon, 2, -1.5, False),
    "rinne.trade": (rinne_trade, 3, -2.0, False),
    "rinne.swallow": (rinne_swallow, 4, -3.5, False),
    "rinne.give": (rinne_give, 2, -1.2, False),
    "rinne.door": (rinne_door, 2, -2.0, False),
    "rinne.door_loop": (rinne_door_loop, 2, -9.0, True),
    "rinne.door_through": (rinne_door_through, 3, -3.0, False),
    "rinne.door_shut": (rinne_door_shut, 2, -2.5, False),
    "rinne.arms_out": (rinne_arms_out, 2, -3.0, False),
    "rinne.arms_in": (rinne_arms_in, 2, -4.0, False),
    "rinne.arm_hit": (rinne_arm_hit, 4, -3.0, False),
    "rinne.arm_catch": (rinne_arm_catch, 2, -3.0, False),
    "rinne.arm_break": (rinne_arm_break, 2, -2.5, False),
    "rinne.cannon_charge": (rinne_cannon_charge, 2, -4.0, False),
    "rinne.cannon_shot": (rinne_cannon_shot, 3, -1.5, False),
    "rinne.cannon_beam": (rinne_cannon_beam, 2, -1.0, False),
    "rinne.beast_call": (rinne_beast_call, 2, -2.5, False),
    "rinne.beast_voice": (rinne_beast_voice, 4, -4.0, False),
    "rinne.beast_split": (rinne_beast_split, 2, -3.0, False),
    "rinne.brush": (rinne_brush, 4, -9.0, False),
    "rinne.heart": (rinne_heart, 2, -5.0, False),
    "rinne.soul": (rinne_soul, 2, -3.0, False),
    "rinne.drum": (rinne_drum, 3, -1.5, False),
    "rinne.drum_small": (rinne_drum_small, 3, -5.0, False),
    "rinne.voice": (rinne_voice, 1, -3.0, True),
    "rinne.bell_strike": (rinne_bell_strike, 2, -1.5, False),
    "rinne.bell_lower": (rinne_bell_lower, 2, -2.5, False),
    "rinne.bell_break": (rinne_bell_break, 2, -2.0, False),
    "rinne.bell_mend": (rinne_bell_mend, 2, -2.0, False),
    "rinne.rod": (rinne_rod, 4, -5.0, False),
    "rinne.bodies": (rinne_bodies, 2, -3.0, False),
    "rinne.husk": (rinne_husk, 2, -1.0, False),
    "rinne.husk_step": (rinne_husk_step, 3, -1.5, False),
    "rinne.return": (rinne_return, 2, -2.0, False),
    "rinne.unseen": (rinne_unseen, 3, -3.0, False),
    "rinne.shades": (rinne_shades, 2, -5.0, False),
    "rinne.star_tone": (rinne_star_tone, 2, -3.0, False),
    "rinne.star_blast": (rinne_star_blast, 2, -0.5, False),
    "susanoo.raise": (susanoo_raise, 2, -0.8, False),
    "susanoo.grow": (susanoo_grow, 2, -1.0, False),
    "susanoo.swing": (susanoo_swing, 4, -1.5, False),
    "susanoo.hit": (susanoo_hit, 3, -2.0, False),
    "susanoo.break": (susanoo_break, 2, -1.0, False),
    "susanoo.clash": (susanoo_clash, 2, -0.8, False),
    "space.hiraishin": (hiraishin_flash, 3, -1.0, False),
    "space.mark": (hiraishin_mark, 3, -6.0, False),
    "space.flicker": (flicker_burst, 3, -2.5, False),
    "genjutsu.heartbeat": (genjutsu_heartbeat, 2, -3.0, False),
    "genjutsu.whispers": (genjutsu_whispers, 2, -6.0, False),
    "genjutsu.crows": (genjutsu_crows, 2, -3.0, False),
    "genjutsu.shatter": (genjutsu_shatter, 2, -2.0, False),
    "genjutsu.drone": (genjutsu_drone, 2, -8.0, True),
    "ui.open": (ui_open, 2, -14.0, False),
    "ui.close": (ui_close, 2, -15.0, False),
    "talk.murmur": (talk_murmur, 8, -15.0, False),
    "ui.hover": (ui_hover, 3, -20.0, False),
    "ui.click": (ui_click, 3, -12.0, False),
    "ui.tab": (ui_tab, 2, -15.0, False),
    "ui.rank_up": (ui_rank_up, 2, -3.0, False),
    "ui.mission_complete": (ui_mission_complete, 2, -3.5, False),
    "creator.music": (creator_music, 1, -5.0, True),
    "creator.brush": (creator_brush, 4, -15.0, False),
    "creator.page": (creator_page, 3, -13.0, False),
    "creator.tick": (creator_tick, 4, -13.0, False),
    "creator.stamp": (creator_stamp, 2, -6.0, False),
    "creator.common": (creator_common, 2, -9.0, False),
    "creator.rare": (creator_rare, 2, -7.0, False),
    "creator.epic": (creator_epic, 2, -5.0, False),
    "creator.legend": (creator_legend, 2, -3.0, False),
    "creator.card": (creator_card, 2, -11.0, False),
    "creator.snip": (creator_snip, 3, -8.0, False),
    "creator.wake": (creator_wake, 2, -6.0, False),
    "ambient.village": (ambient_village, 2, -10.0, True),
    "ambient.sanctuary": (ambient_sanctuary, 2, -10.0, True),
    "insect.hum_small": (insect_hum_small, 3, -6.0, False),
    "insect.hum_large": (insect_hum_large, 3, -4.0, False),
    "insect.itch": (insect_itch, 2, -10.0, False),
    "insect.burst": (insect_burst, 3, -4.0, False),
    "insect.recall": (insect_recall, 2, -6.0, False),
    "news.scroll": (news_scroll, 2, -4.0, False),
    "news.drum": (news_drum, 2, -1.5, False),
    "news.bird_cry": (news_bird_cry, 2, -5.0, False),
    "news.bird_wings": (news_bird_wings, 2, -7.0, False),
}
