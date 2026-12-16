from pathlib import Path
import json
import tempfile
import unittest

from runtime_inventory import inventory


class InventoryTest(unittest.TestCase):
    def test_licenses_hashes_and_private_paths(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            pom = root / "org.example/book/1/abc/book.pom"
            pom.parent.mkdir(parents=True)
            pom.write_text('<project xmlns="urn:maven"><licenses><license><name>MIT</name></license></licenses></project>')
            jar = root / "secret-local-path.jar"
            jar.write_bytes(b"abc")
            row = dict(group="org.example", name="book", version="1", path=str(jar))
            report = inventory([row, row, dict(row, version="2")], root)
            self.assertNotIn(tmp, json.dumps(report))
            first, second = report["components"]
            self.assertEqual(first["licenses"][0]["license"]["name"], "MIT")
            self.assertEqual(first["hashes"][0]["content"], "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
            self.assertNotIn("licenses", second)

    def test_empty_graph_fails(self):
        with self.assertRaises(ValueError):
            inventory([], Path("."))


if __name__ == "__main__":
    unittest.main()
