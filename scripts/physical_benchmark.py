"""Run the five Lee.pe macrobenchmarks on a dedicated physical Android device."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time

ROOT = Path(__file__).resolve().parents[1]
EXPECTED = {"startupCold", "libraryScroll", "epubOpen", "curl", "cut"}


def serial_for_test(output):
    devices = [line.split() for line in output.splitlines()[1:] if line.strip()]
    if len(devices) != 1 or devices[0][1:] != ["device"]:
        raise ValueError("Conecta un único dispositivo autorizado para pruebas.")
    return devices[0][0]


def validate_device(serial, properties, packages, scale):
    if serial.startswith("emulator-") or "1" in (properties["ro.kernel.qemu"], properties["ro.boot.qemu"]):
        raise ValueError("Se requiere hardware físico.")
    if int(properties["ro.build.version.sdk"]) < 28:
        raise ValueError("Se necesita Android 9 o posterior.")
    if any(line.strip() in {"package:pe.lee.app", "package:pe.lee.benchmark"} for line in packages.splitlines()):
        raise ValueError("Utiliza un teléfono de prueba sin Lee.pe para proteger la biblioteca existente.")
    if scale != "null" and float(scale) <= 0:
        raise ValueError("Activa las animaciones en el teléfono de prueba.")


def collect(directory, started):
    results = {}
    for file in directory.rglob("*benchmarkData.json"):
        if file.stat().st_mtime_ns < started:
            continue
        data = json.loads(file.read_text(encoding="utf-8"))
        for row in data["benchmarks"]:
            name = row["name"]
            if name in EXPECTED:
                metrics = {**row.get("metrics", {}), **row.get("sampledMetrics", {})}
                if not metrics:
                    raise ValueError(f"Sin métricas para {name}")
                results[name] = metrics
    missing = EXPECTED - results.keys()
    if missing:
        raise ValueError("Faltan mediciones nuevas de " + ", ".join(sorted(missing)))
    return results


def main():
    if not shutil.which("adb"):
        raise ValueError("No se encontró adb en PATH. Instala Android SDK Platform Tools.")
    serial = serial_for_test(subprocess.check_output(["adb", "devices"], text=True))

    def shell(*args):
        return subprocess.check_output(["adb", "-s", serial, "shell", *args], text=True).strip()

    props = {key: shell("getprop", key) for key in
             ("ro.product.model", "ro.build.version.sdk", "ro.kernel.qemu", "ro.boot.qemu")}
    validate_device(serial, props, shell("pm", "list", "packages"), shell("settings", "get", "global", "animator_duration_scale"))
    started = time.time_ns()
    wrapper = "gradlew.bat" if os.name == "nt" else "gradlew"
    subprocess.run([str(ROOT / wrapper), "--no-daemon", "--rerun-tasks", "-PenableBenchmarks=true",
                    ":benchmark:connectedBenchmarkAndroidTest"], cwd=ROOT, check=True,
                   env={**os.environ, "ANDROID_SERIAL": serial})
    reports = ROOT / "benchmark/build/outputs"
    summary = {"device": props, "commit": subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip(),
               "benchmarks": collect(reports, started)}
    destination = reports / f"physical-{started}.json"
    destination.write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
    print(destination)


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        sys.exit(str(error))
