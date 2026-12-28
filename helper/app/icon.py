"""Draws the icon of the program from the same grid as ui/cat.js. Needs Pillow."""
import pathlib, re
from PIL import Image, ImageDraw

here = pathlib.Path(__file__).resolve().parent
source = (here / "ui" / "cat.js").read_text(encoding="utf-8")
grid = re.findall(r'"([.KEPNIWL]{16})"', source)
colors = dict(re.findall(r'(\w): "(#\w{6})"', source))
size, cell = 1024, 56
icon = Image.new("RGBA", (size, size), (0, 0, 0, 0))
pen = ImageDraw.Draw(icon)
pen.rounded_rectangle((64, 64, size - 64, size - 64), 200, fill="#8fb6dd")
pen.rounded_rectangle((64, 700, size - 64, size - 64), 200, fill="#6f9c57")
pen.rectangle((64, 700, size - 64, 800), fill="#6f9c57")
left = (size - 14 * cell) // 2 + cell // 2
for y, row in enumerate(grid):
    for x, sign in enumerate(row):
        if sign != ".":
            at = (left + x * cell, 140 + y * cell)
            pen.rectangle((*at, at[0] + cell - 1, at[1] + cell - 1), fill=colors[sign])
out = here / "icons"
out.mkdir(exist_ok=True)
icon.resize((512, 512), Image.LANCZOS).save(out / "icon.png")
icon.save(out / "icon.icns")
icon.save(out / "icon.ico", sizes=[(n, n) for n in (16, 24, 32, 48, 64, 128, 256)])
