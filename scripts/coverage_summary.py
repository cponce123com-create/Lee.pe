"""Summarize Kover JVM line counters without treating missing reports as zero."""

import argparse
from pathlib import Path
import xml.etree.ElementTree as ET

REPORTS = (
    ("Total JVM", "build/reports/kover/report.xml", None),
    ("Domain", "core/domain/build/reports/kover/report.xml", 60),
    ("Data", "data/build/reports/kover/reportDebug.xml", 50),
    ("App", "app/build/reports/kover/reportDebug.xml", 30),
    ("Library", "feature/library/build/reports/kover/reportDebug.xml", 40),
    ("Notes", "feature/notes/build/reports/kover/reportDebug.xml", 40),
    ("Sharecard", "feature/sharecard/build/reports/kover/reportDebug.xml", 40),
)


# Android run 49722643659, commit 6e9c5e2c, rounded down to two decimal places. Release thresholds stay in Kover.
BASELINE = {"App": (1049, 10000), "Library": (1760, 10000)}


def regressions(root: Path):
    for name, relative, target in REPORTS:
        if target is None:
            continue
        try:
            node = ET.parse(root / relative).getroot().find("counter[@type='LINE']")
            if node is None:
                raise ValueError("Missing LINE counter")
            covered, missed = int(node.attrib["covered"]), int(node.attrib["missed"])
            if min(covered, missed) < 0 or covered + missed == 0:
                raise ValueError("Invalid counters")
        except (OSError, ET.ParseError, KeyError, ValueError):
            yield f"{name}: falta un informe de cobertura válido"
            continue
        minimum, base = BASELINE.get(name, (target, 100))
        if covered * base < minimum * (covered + missed):
            yield f"{name}: {100 * covered / (covered + missed):.3f}% < {100 * minimum / base:.3f}%"


def summarize(root: Path) -> str:
    lines = [
        "### Cobertura de líneas JVM (Kover)",
        "",
        "Las pruebas de dispositivo API 26/35 no se suman a estos porcentajes.",
        "Código generado excluido; código de producción incluido.",
        "",
        "| Módulo | Cubiertas / total | Cobertura | Meta | Estado |",
        "|---|---:|---:|---:|---|",
    ]
    gaps = []
    for name, relative, target in REPORTS:
        path = root / relative
        goal = "—" if target is None else f"{target}%"
        if not path.exists():
            lines.append(f"| {name} | — | — | {goal} | Informe ausente |")
            continue
        try:
            counter = ET.parse(path).getroot().find("counter[@type='LINE']")
            if counter is None:
                raise ValueError("Missing LINE counter")
            covered = int(counter.attrib["covered"])
            missed = int(counter.attrib["missed"])
            if min(covered, missed) < 0:
                raise ValueError("Negative counters")
        except (ET.ParseError, KeyError, ValueError):
            lines.append(f"| {name} | — | — | {goal} | Informe inválido |")
            continue
        total = covered + missed
        if not total:
            lines.append(f"| {name} | 0 / 0 | — | {goal} | Sin líneas medibles |")
            continue
        percent = 100 * covered / total
        status = "Informativo"
        if target is not None:
            gap = max(0, (target * total + 99) // 100 - covered)
            status = "Pendiente" if gap else "Cumplida"
            if gap:
                unit = "línea adicional" if gap == 1 else "líneas adicionales"
                gaps.append(f"- **{name}** requiere cubrir {gap} {unit} para llegar al {target}%.")
        lines.append(f"| {name} | {covered} / {total} | {percent:.2f}% | {goal} | {status} |")
    if gaps:
        lines.extend(["", "### Líneas que faltan con el tamaño actual de cada módulo", "", *gaps])
    return "\n".join(lines) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=Path("."))
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    if args.check:
        errors = list(regressions(args.root))
        for message in errors:
            print(f"::error::{message}")
        raise SystemExit(int(bool(errors)))
    print(summarize(args.root), end="")
