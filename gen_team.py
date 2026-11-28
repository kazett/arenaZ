#!/usr/bin/env python3
"""Generate aset HUD team: plate (kiri/tengah/kanan) + ikon shield + font hud_team.json.
Plate abu-abu (grayscale) biar diwarnai warna team lewat tint font di plugin.
Jalanin: python3 gen_team.py (butuh Pillow).
"""
import json
from PIL import Image

H = 13


def gray(v, a=255):
    return (v, v, v, a)


def row_color(y):
    # baris border atas/bawah terang, isi gradasi gelap
    if y == 0:
        return 255
    if y == H - 1:
        return 190
    if y == 1:
        return 150
    return int(118 - (y - 2) * 2.4)


def corner_inside(dx, dy, r):
    return dx * dx + dy * dy <= r * r


def plate_piece(w, left, right):
    im = Image.new("RGBA", (w, H), (0, 0, 0, 0))
    px = im.load()
    r = 3.0
    for y in range(H):
        for x in range(w):
            inside = True
            edge = y in (0, H - 1)
            if left:
                if x == 0:
                    edge = True
                if x + 0.5 < r and (y + 0.5 < r or y + 0.5 > H - r):
                    cy = r if y + 0.5 < r else H - r
                    dx, dy = r - (x + 0.5), cy - (y + 0.5)
                    inside = corner_inside(dx, dy, r)
                    if inside and not corner_inside(dx, dy, r - 1.2):
                        edge = True
            if right:
                if x == w - 1:
                    edge = True
                if x + 0.5 > w - r and (y + 0.5 < r or y + 0.5 > H - r):
                    cy = r if y + 0.5 < r else H - r
                    dx, dy = (x + 0.5) - (w - r), cy - (y + 0.5)
                    inside = corner_inside(dx, dy, r)
                    if inside and not corner_inside(dx, dy, r - 1.2):
                        edge = True
            if not inside:
                continue
            v = 255 if edge else row_color(y)
            if edge and y == H - 1:
                v = 190
            px[x, y] = gray(v, 245 if edge else 225)
    return im


SHIELD = [
    ".######.",
    "########",
    "########",
    "########",
    ".######.",
    "..####..",
    "...##...",
    "........",
]


def shield():
    im = Image.new("RGBA", (8, 8), (0, 0, 0, 0))
    px = im.load()
    for y, row in enumerate(SHIELD):
        for x, ch in enumerate(row):
            if ch == "#":
                px[x, y] = (255, 255, 255, 255)
    # garis tengah biar kebaca shield
    for y in range(1, 5):
        px[3, y] = (200, 215, 230, 255)
        px[4, y] = (200, 215, 230, 255)
    for x in (2, 3, 4, 5):
        px[x, 2] = (200, 215, 230, 255)
    return im


def main():
    plate_piece(4, True, False).save("hud_team_l.png")
    plate_piece(8, False, False).save("hud_team_m.png")
    plate_piece(4, False, True).save("hud_team_r.png")
    shield().save("hud_team_icon.png")

    base = json.load(open("hud.json"))["providers"]
    space = base[0]
    ascii_p = dict(base[1])
    ascii_p["ascent"] = 4
    ascii_p["height"] = 8

    def bm(f, ch, ascent, height):
        return {"type": "bitmap", "file": "zetminigames:font/" + f, "ascent": ascent,
                "height": height, "chars": [ch]}

    providers = [
        space,
        ascii_p,
        bm("hud_team_l.png", "", 7, H),
        bm("hud_team_m.png", "", 7, H),
        bm("hud_team_r.png", "", 7, H),
        bm("hud_team_icon.png", "", 4, 8),
    ]
    with open("hud_team.json", "w") as f:
        json.dump({"providers": providers}, f, indent=2)


if __name__ == "__main__":
    main()
