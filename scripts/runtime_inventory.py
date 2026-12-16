"""Inventory the resolved Android runtime without publishing Gradle cache paths."""
import hashlib
import json
import os
from pathlib import Path
import xml.etree.ElementTree as ET


def declared_licenses(cache, group, name, version):
    names = set()
    for pom in (cache / group / name / version).glob("*/*.pom"):
        for node in ET.parse(pom).findall("./{*}licenses/{*}license/{*}name"):
            if node.text and node.text.strip():
                names.add(node.text.strip())
    return sorted(names)


def inventory(rows, cache):
    components = {}
    for row in rows:
        group, name, version = (row[key] for key in ("group", "name", "version"))
        if any(not part or "/" in part or part in (".", "..") for part in (group, name, version)):
            raise ValueError("Invalid Maven coordinates")
        purl = f"pkg:maven/{group}/{name}@{version}"
        file = Path(row["path"])
        digest = hashlib.sha256()
        with file.open("rb") as stream:
            for chunk in iter(lambda: stream.read(1024 * 1024), b""):
                digest.update(chunk)
        ref = purl + "#" + digest.hexdigest()
        item = dict(type="library", group=group, name=name, version=version, purl=purl)
        item["bom-ref"] = ref
        item["hashes"] = [{"alg": "SHA-256", "content": digest.hexdigest()}]
        labels = declared_licenses(cache, group, name, version)
        if labels:
            item["licenses"] = [{"license": {"name": label}} for label in labels]
        components[ref] = item
    if not components:
        raise ValueError("Empty release classpath")
    return dict(bomFormat="CycloneDX", specVersion="1.5", version=1,
                components=[components[key] for key in sorted(components)])


if __name__ == "__main__":
    home = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
    report = inventory(json.loads(Path("build/runtime-input.json").read_text()), home / "caches/modules-2/files-2.1")
    out = Path("build/reports/runtime")
    out.mkdir(parents=True, exist_ok=True)
    (out / "bom.json").write_text(json.dumps(report, indent=2))
    pending = sorted({item["purl"] for item in report["components"] if "licenses" not in item})
    (out / "review.txt").write_text("\n".join(pending))
    print(f'{len(report["components"])} artefactos, {len(pending)} sin licencia declarada en el POM local.')
