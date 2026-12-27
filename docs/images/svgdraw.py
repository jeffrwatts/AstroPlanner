"""Small SVG drawing helpers shared by the feature diagrams (docs/images/photometry-*.py).

Text conventions in box lines: a leading "!" is bold, a leading "~" is smaller and grey.
Arrows point the way data flows (source -> consumer) unless a diagram says otherwise.
"""

FONT = "Helvetica, Arial, sans-serif"
CACHE_FILL = "#eef3f8"
USER_FILL = "#fdf3e3"
SHARED_FILL = "#ececec"
OUTSIDE_FILL = "#f4f4f4"


def esc(s):
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


class Canvas:
    def __init__(self, width, height):
        self.w, self.h = width, height
        self.out = [
            f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" viewBox="0 0 {width} {height}">',
            '<defs><marker id="a" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">'
            '<path d="M0,0 L10,5 L0,10 z" fill="#222"/></marker>'
            '<marker id="o" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">'
            '<path d="M0,0 L10,5 L0,10" fill="none" stroke="#222" stroke-width="1.4"/></marker></defs>',
            f'<rect width="{width}" height="{height}" fill="#ffffff"/>',
        ]

    def text(self, x, y, s, size=14, bold=False, anchor="start", color="#222", italic=False):
        style = ' font-style="italic"' if italic else ""
        self.out.append(
            f'<text x="{x}" y="{y}" text-anchor="{anchor}" font-family="{FONT}" font-size="{size}" '
            f'font-weight="{"bold" if bold else "normal"}" fill="{color}"{style}>{esc(s)}</text>')

    def box(self, x, y, w, h, lines, fill="#ffffff", size=14, rx=6, stroke="#222", dash=None, align="middle"):
        d = f' stroke-dasharray="{dash}"' if dash else ""
        self.out.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{fill}" stroke="{stroke}" stroke-width="1.4"{d}/>')
        lh = size * 1.3
        top = y + h / 2 - lh * (len(lines) - 1) / 2 + size * 0.35
        tx = x + w / 2 if align == "middle" else x + 12
        for i, line in enumerate(lines):
            bold = line.startswith("!")
            s = line.lstrip("!")
            small = s.startswith("~")
            s = s.lstrip("~")
            self.text(tx, top + i * lh, s, size=size - 2 if small else size, bold=bold, anchor=align, color="#555" if small else "#222")

    def region(self, x, y, w, h, title=None, solid=False, rx=14, fill="none"):
        stroke = 'stroke="#222" stroke-width="1.6"' if solid else 'stroke="#aaa" stroke-width="1.2" stroke-dasharray="4 3"'
        self.out.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{fill}" {stroke}/>')
        if title:
            self.text(x + 16, y + 24, title, size=15, bold=True)

    def arrow(self, points, label=None, at=None, dashed=False, open_head=False, both=False, anchor="start"):
        d = "M" + " L".join(f"{px},{py}" for px, py in points)
        dash = ' stroke-dasharray="6 4"' if dashed else ""
        head = "o" if open_head else "a"
        start = f' marker-start="url(#{head})"' if both else ""
        self.out.append(f'<path d="{d}" fill="none" stroke="#222" stroke-width="1.3"{dash}{start} marker-end="url(#{head})"/>')
        if label:
            lx, ly = at
            for i, line in enumerate(label.split("\n")):
                self.text(lx, ly + i * 16, line, size=13, anchor=anchor, color="#333")

    def line(self, points, dashed=False, color="#222", width=1.3):
        d = "M" + " L".join(f"{px},{py}" for px, py in points)
        dash = ' stroke-dasharray="6 4"' if dashed else ""
        self.out.append(f'<path d="{d}" fill="none" stroke="{color}" stroke-width="{width}"{dash}/>')

    def table(self, x, y, w, name, note, columns, fill=CACHE_FILL, row=18):
        """A database table: name and note in the header, then one line per column ("*" marks the key)."""
        h = 44 + row * len(columns) + 8
        self.out.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="4" fill="#ffffff" stroke="#222" stroke-width="1.4"/>')
        self.out.append(f'<rect x="{x}" y="{y}" width="{w}" height="40" rx="4" fill="{fill}" stroke="#222" stroke-width="1.4"/>')
        self.text(x + 10, y + 18, name, size=14, bold=True)
        self.text(x + 10, y + 34, note, size=12, color="#555")
        for i, c in enumerate(columns):
            key = c.startswith("*")
            self.text(x + 10, y + 58 + i * row, c.lstrip("*"), size=12, bold=key, color="#222" if key else "#444")
        return h

    def save(self, path):
        self.out.append("</svg>")
        with open(path, "w") as f:
            f.write("\n".join(self.out) + "\n")
