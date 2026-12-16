import json
from pathlib import Path
import tempfile
import unittest

from physical_benchmark import EXPECTED, collect, serial_for_test, validate_device


class PhysicalBenchmarkTest(unittest.TestCase):
    def test_single_authorized_device(self):
        header = "List of devices attached\n"
        self.assertEqual(serial_for_test(header + "abc\tdevice\n"), "abc")
        for bad in ["", "abc offline", "abc unauthorized", "a device\nb device"]:
            with self.assertRaises(ValueError):
                serial_for_test(header + bad)

    def test_device_guards(self):
        props = {"ro.kernel.qemu": "", "ro.boot.qemu": "", "ro.build.version.sdk": "33"}
        validate_device("usb", props, "package:com.other", "1.0")
        for name, extra, packages, scale in [
                ("emulator-1234", {}, "", "1"), ("usb", {"ro.kernel.qemu": "1"}, "", "1"),
                ("usb", {"ro.build.version.sdk": "27"}, "", "1"), ("usb", {}, "package:pe.lee.app", "1"),
                ("usb", {}, "", "0")]:
            with self.assertRaises(ValueError):
                validate_device(name, {**props, **extra}, packages, scale)

    def test_requires_current_complete_measurements(self):
        with tempfile.TemporaryDirectory() as directory:
            folder = Path(directory)
            file = folder / "test-benchmarkData.json"
            rows = [{"name": name, "sampledMetrics": {"frameDurationCpuMs": {"P95": 10}}} for name in EXPECTED]
            file.write_text(json.dumps({"benchmarks": rows}))
            self.assertEqual(set(collect(folder, 0)), EXPECTED)
            with self.assertRaises(ValueError):
                collect(folder, file.stat().st_mtime_ns + 1)
            file.write_text(json.dumps({"benchmarks": rows[:-1]}))
            with self.assertRaises(ValueError):
                collect(folder, 0)
