"""Build a readable HTML preview from the shared LaTeX report.

The LaTeX file remains the source of truth. Edge prints the resulting HTML to PDF.
This intentionally handles the subset of LaTeX used by this report only.
"""

from __future__ import annotations

import html
import re
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "docs/rapport/rapport-pfa-logitrack.tex"
OUTPUT = ROOT / "docs/rapport/rapport-pfa-logitrack-apercu.html"


def inline(value: str) -> str:
    value = value.replace(r"$\rightarrow$", "→").replace(r"$\leftarrow$", "←")
    value = value.replace(r"\&", "&")
    value = value.replace("--", "–").replace("~", " ")
    value = html.escape(value, quote=False)
    for command, tag in (("textbf", "strong"), ("textit", "em"), ("texttt", "code")):
        pattern = re.compile(r"\\" + command + r"\{((?:\\[{}]|[^{}])*)\}")
        while True:
            updated = pattern.sub(rf"<{tag}>\1</{tag}>", value)
            if updated == value:
                break
            value = updated
    value = re.sub(r"\\(?:emph|url)\{([^{}]*)\}", r"\1", value)
    return value.replace(r"\{", "{").replace(r"\}", "}").replace(r"\textwidth", "")


def brace_title(line: str) -> str:
    start = line.find("{")
    end = line.rfind("}")
    return line[start + 1 : end] if start >= 0 and end > start else ""


def render_table(lines: list[str], number: int) -> tuple[str, str]:
    caption = next((brace_title(line) for line in lines if line.startswith(r"\caption{")), f"Tableau {number}")
    start = next((i for i, line in enumerate(lines) if line.startswith(r"\begin{tabularx}")), -1)
    end = next((i for i, line in enumerate(lines) if line.startswith(r"\end{tabularx}")), -1)
    if start < 0 or end < 0:
        return "", caption
    raw = " ".join(lines[start + 1 : end]).replace(r"\hline", "")
    rows: list[str] = []
    for row_number, raw_row in enumerate(raw.split(r"\\")):
        cells = [cell.strip() for cell in re.split(r"(?<!\\)&", raw_row) if cell.strip()]
        if not cells:
            continue
        tag = "th" if row_number == 0 else "td"
        rows.append("<tr>" + "".join(f"<{tag}>{inline(cell)}</{tag}>" for cell in cells) + "</tr>")
    markup = f'<figure class="report-table"><figcaption>Tableau {number} — {inline(caption)}</figcaption><table>{"".join(rows)}</table></figure>'
    return markup, caption


def build() -> None:
    source = SOURCE.read_text(encoding="utf-8")
    lines = source[source.index(r"\begin{document}") :].splitlines()
    body: list[str] = []
    toc: list[tuple[int, str, str]] = []
    captions: list[str] = []
    paragraph: list[str] = []
    heading_number = 0
    chapter_number = 0
    section_number = 0
    list_kind: str | None = None
    in_title = False

    def flush() -> None:
        if paragraph:
            body.append(f"<p>{inline(' '.join(paragraph))}</p>")
            paragraph.clear()

    index = 0
    while index < len(lines):
        line = lines[index].strip()
        index += 1
        if line.startswith("%"):
            continue
        if line == r"\begin{titlepage}":
            in_title = True
            continue
        if line == r"\end{titlepage}":
            in_title = False
            continue
        if in_title:
            continue
        if line.startswith(r"\begin{table}"):
            flush()
            table_lines = []
            while index < len(lines) and not lines[index].strip().startswith(r"\end{table}"):
                table_lines.append(lines[index].strip())
                index += 1
            index += 1
            table, caption = render_table(table_lines, len(captions) + 1)
            if table:
                body.append(table)
                captions.append(caption)
            continue
        heading = re.match(r"\\(chapter|section|subsection)(\*?)\{(.+)\}$", line)
        if heading:
            flush()
            kind, starred, title = heading.groups()
            heading_number += 1
            target = f"section-{heading_number}"
            level = {"chapter": 1, "section": 2, "subsection": 3}[kind]
            if kind == "chapter" and not starred:
                chapter_number += 1
                section_number = 0
                title = f"{chapter_number}. {title}"
            elif kind == "section" and chapter_number and not starred:
                section_number += 1
                title = f"{chapter_number}.{section_number} {title}"
            body.append(f'<h{level} id="{target}">{inline(title)}</h{level}>')
            if not (kind == "chapter" and title in ("Dédicaces", "Remerciements")):
                toc.append((level, title, target))
            continue
        if line.startswith(r"\begin{enumerate}") or line.startswith(r"\begin{itemize}"):
            flush()
            list_kind = "ol" if "enumerate" in line else "ul"
            body.append(f"<{list_kind}>")
            continue
        if line.startswith(r"\end{enumerate}") or line.startswith(r"\end{itemize}"):
            flush()
            if list_kind:
                body.append(f"</{list_kind}>")
            list_kind = None
            continue
        if line.startswith(r"\item"):
            flush()
            body.append(f"<li>{inline(line[5:].strip())}</li>")
            continue
        if not line:
            flush()
            continue
        if line.startswith((r"\begin{document}", r"\addcontentsline", r"\tableofcontents", r"\listoftables", r"\clearpage", r"\pagenumbering", r"\end{document}")):
            flush()
            continue
        paragraph.append(line)
    flush()

    toc_html = "".join(
        f'<li class="toc-{level}"><a href="#{target}">{inline(title)}</a></li>'
        for level, title, target in toc
    )
    table_list = "".join(f"<li>Tableau {n} — {inline(caption)}</li>" for n, caption in enumerate(captions, 1))
    output = f'''<!doctype html><html lang="fr"><head><meta charset="utf-8"><title>LogiTrack — Rapport PFA, version de travail</title>
<style>
@page {{ size: A4; margin: 20mm 19mm 19mm; }}
* {{ box-sizing: border-box; }}
body {{ margin: 0; color: #20313a; font: 11pt/1.5 Georgia, "Times New Roman", serif; }}
.cover {{ height: 245mm; display: flex; flex-direction: column; justify-content: space-between; padding: 14mm 4mm; break-after: page; break-inside: avoid; background: linear-gradient(140deg,#f4f9f6,#fff 62%); }}
.cover-top {{ color:#1c776d; font: bold 11pt/1.3 Arial,sans-serif; letter-spacing:2px; text-transform:uppercase; }}
.cover-center {{ border-left:6px solid #178c7c; padding:12mm 0 12mm 12mm; }}
.cover-center h1 {{ margin:0; border:0; break-before:auto; color:#0d3040; font: bold 48pt/1 Arial,sans-serif; letter-spacing:-3px; }}
.cover-center p {{ max-width:125mm; margin:8mm 0 0; color:#365c60; font: 19pt/1.3 Arial,sans-serif; }}
.cover-meta {{ border-top:1px solid #aecdc2; padding-top:9mm; color:#28454b; font:11pt/1.7 Arial,sans-serif; }}
.cover-meta strong {{ display:inline-block; min-width:42mm; color:#0c665c; }}
.draft {{ display:inline-block; margin-top:7mm; padding:2mm 4mm; border-radius:3mm; color:#7a5331; background:#fff1dc; font:bold 9pt Arial,sans-serif; }}
.front {{ break-after:page; }}
.front h2 {{ margin-top:9mm; }}
h1,h2,h3 {{ font-family:Arial,"Segoe UI",sans-serif; color:#123e49; break-after:avoid; }}
h1 {{ margin:13mm 0 5mm; padding-bottom:3mm; border-bottom:2px solid #1b9c87; font-size:21pt; break-before:page; }}
h2 {{ margin:8mm 0 3mm; font-size:15pt; }}
h3 {{ margin:6mm 0 2mm; font-size:12pt; color:#1b756c; }}
p {{ margin:0 0 4mm; text-align:justify; orphans:3; widows:3; }}
li {{ margin-bottom:2mm; }}
code {{ color:#136f68; font:9.5pt Consolas,monospace; overflow-wrap:anywhere; }}
.toc {{ padding-left:0; list-style:none; font:10pt/1.5 Arial,sans-serif; }}
.toc li {{ border-bottom:1px dotted #cbd7d2; padding:1.5mm 0; }}
.toc a {{ color:#204752; text-decoration:none; }}
.toc-2 {{ padding-left:8mm !important; }} .toc-3 {{ padding-left:16mm !important; font-size:9pt; }}
.table-list {{ font:9pt/1.45 Arial,sans-serif; }}
.report-table {{ margin:5mm 0 8mm; break-inside:avoid; }}
figcaption {{ margin-bottom:2mm; color:#1b756c; font:bold 9pt Arial,sans-serif; }}
table {{ width:100%; border-collapse:collapse; font:8.5pt/1.32 Arial,sans-serif; }}
th,td {{ border:1px solid #b8cbc5; padding:2.3mm; vertical-align:top; overflow-wrap:anywhere; }}
th {{ background:#e8f3ef; color:#174a50; text-align:left; }}
tr {{ break-inside:avoid; }}
@media screen {{ body {{ max-width:190mm; margin:auto; padding:12mm; background:#fff; }} .cover {{ height:270mm; }} }}
</style></head><body>
<section class="cover"><div class="cover-top">Projet de fin d'année · 4e année ingénierie informatique et réseaux</div>
<div class="cover-center"><h1>LogiTrack</h1><p>Plateforme de suivi du transport routier de marchandises</p><span class="draft">RAPPORT COMMUN — VERSION DE TRAVAIL</span></div>
<div class="cover-meta"><div><strong>Réalisé par</strong> Moutia Mohamed Amine · Bouchemakhete Marounae</div><div><strong>Établissement</strong> À compléter</div><div><strong>Encadrant</strong> À compléter</div><div><strong>Année universitaire</strong> À compléter</div></div></section>
<section class="front"><h2>Sommaire</h2><ul class="toc">{toc_html}</ul><h2>Liste des tableaux</h2><ol class="table-list">{table_list}</ol></section>
<main>{''.join(body)}</main></body></html>'''
    OUTPUT.write_text(output, encoding="utf-8")
    print(f"HTML: {OUTPUT}")
    print(f"Sections: {len(toc)}; tables: {len(captions)}")


if __name__ == "__main__":
    build()
