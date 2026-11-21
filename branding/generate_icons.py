#!/usr/bin/env python3
"""Generates every app icon/logo from branding/logo.png (transparent PNG export of branding/logo.svg).

On dark backgrounds the logo's black lower housing would vanish, so dark variants put the unchanged
logo on a white rounded plaque (the in-app header draws that plaque itself in Compose).
Run from the repository root after replacing the logo:  python3 branding/generate_icons.py
Requires Pillow and numpy.
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
WHITE, BLACK = (255, 255, 255, 255), (0, 0, 0, 255)


def load_logo() -> Image.Image:
    im = Image.open(ROOT / "branding/logo.png").convert("RGBA")
    return im.crop(im.getbbox())  # trim transparent margins


LOGO = load_logo()


def fit(img: Image.Image, height: int) -> Image.Image:
    """Logo scaled to the given height (it is taller than wide)."""
    w = round(img.width * height / img.height)
    return img.resize((w, height), Image.LANCZOS)


def canvas(size: int, logo_height: int, bg=(0, 0, 0, 0), logo: Image.Image = LOGO) -> Image.Image:
    out = Image.new("RGBA", (size, size), bg)
    l = fit(logo, logo_height)
    out.alpha_composite(l, ((size - l.width) // 2, (size - l.height) // 2))
    return out


def save(img: Image.Image, rel: str, opaque: bool = False) -> None:
    path = ROOT / rel
    path.parent.mkdir(parents=True, exist_ok=True)
    (img.convert("RGB") if opaque else img).save(path, optimize=True)
    print(f"  {rel}  {img.width}x{img.height}")


def monochrome(logo: Image.Image) -> Image.Image:
    """Single-colour glyph for Android themed icons: the black parts opaque, white and red transparent."""
    a = np.asarray(logo).astype(np.float32) / 255
    r, g, b, alpha = a[..., 0], a[..., 1], a[..., 2], a[..., 3]
    mx = np.maximum(np.maximum(r, g), b)
    mask = np.clip((0.45 - mx) / 0.2, 0, 1) * alpha
    out = np.zeros_like(a)
    out[..., 3] = mask
    return Image.fromarray((out * 255).astype(np.uint8), "RGBA")


def plaque(logo_height: int) -> Image.Image:
    """The unchanged logo on a white rounded plaque, for dark backgrounds."""
    l = fit(LOGO, logo_height)
    pad = round(logo_height * 0.16)
    w, h = l.width + 2 * pad, l.height + 2 * pad
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    ImageDraw.Draw(out).rounded_rectangle((0, 0, w - 1, h - 1), radius=round(h * 0.22), fill=WHITE)
    out.alpha_composite(l, (pad, pad))
    return out


def rounded_tile(size: int, logo_height: int) -> Image.Image:
    """Desktop icon: white rounded tile with a light edge (reads on light panels too)."""
    s = size / 256
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ImageDraw.Draw(out).rounded_rectangle(
        (16 * s, 16 * s, 240 * s, 240 * s), radius=52 * s, fill=WHITE, outline=(212, 212, 208, 255), width=max(1, round(3 * s)),
    )
    l = fit(LOGO, logo_height)
    out.alpha_composite(l, ((size - l.width) // 2, (size - l.height) // 2))
    return out


def main() -> None:
    print("App header (Compose resources)")
    save(fit(LOGO, 192), "shared/src/commonMain/composeResources/drawable/logo.png")

    print("Android")
    # Adaptive icon: 108dp canvas, content must stay inside the 66dp safe circle.
    for dpi, scale in {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}.items():
        size, h = round(108 * scale), round(50 * scale)
        save(canvas(size, h), f"androidApp/src/main/res/drawable-{dpi}/ic_launcher_foreground.png")
        save(canvas(size, h, logo=monochrome(LOGO)), f"androidApp/src/main/res/drawable-{dpi}/ic_launcher_monochrome.png")
    # Splash (Android 12+): 288dp canvas, content inside the 192dp circle; xxxhdpi, scaled down by Android.
    save(canvas(288 * 4, 136 * 4), "androidApp/src/main/res/drawable-xxxhdpi/splash_logo.png")
    # Dark splash: the plaque's rounded corners must stay inside the 192dp circle (max. ~155dp high).
    save(canvas(288 * 4, 150 * 4, logo=plaque(1000)), "androidApp/src/main/res/drawable-night-xxxhdpi/splash_logo.png")

    print("iOS")
    ios = "iosApp/iosApp/Assets.xcassets"
    save(canvas(1024, 700, WHITE), f"{ios}/AppIcon.appiconset/AppIcon.png", opaque=True)
    save(canvas(1024, 700, BLACK, logo=plaque(1000)), f"{ios}/AppIcon.appiconset/AppIcon-Dark.png", opaque=True)
    for n, h in {"": 140, "@2x": 280, "@3x": 420}.items():
        save(fit(LOGO, h), f"{ios}/LaunchLogo.imageset/LaunchLogo{n}.png")
        save(fit(plaque(1000), h), f"{ios}/LaunchLogo.imageset/LaunchLogo-Dark{n}.png")

    print("Desktop")
    tile = rounded_tile(1024, 600)
    save(tile.resize((512, 512), Image.LANCZOS), "desktopApp/src/main/resources/icon.png")
    tile.save(ROOT / "desktopApp/icons/icon.ico", sizes=[(s, s) for s in (256, 128, 64, 48, 32, 16)])
    tile.save(ROOT / "desktopApp/icons/icon.icns")
    print("  desktopApp/icons/icon.ico, icon.icns")

    print("Web")
    web = "webApp/src/wasmJsMain/resources"
    save(canvas(512, 350, WHITE), f"{web}/icon-512.png", opaque=True)
    save(canvas(192, 131, WHITE), f"{web}/icon-192.png", opaque=True)
    save(canvas(512, 290, WHITE), f"{web}/icon-maskable-512.png", opaque=True)  # inside the 80% safe circle


if __name__ == "__main__":
    main()
