from pathlib import Path
import json
import tempfile
import unittest

from runtime_inventory import declared_licenses, inventory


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

    def test_parent_pom_and_cycle(self):
        with tempfile.TemporaryDirectory() as tmp:
            cache = Path(tmp)
            child = cache / "org.example/child/1/hash/child.pom"
            parent = cache / "org.example/parent/1/hash/parent.pom"
            for file in (child, parent):
                file.parent.mkdir(parents=True)
            link = "<parent><groupId>org.example</groupId><artifactId>parent</artifactId><version>1</version></parent>"
            child.write_text(f"<project>{link}</project>")
            parent.write_text(f"<project>{link}</project>")
            self.assertEqual([], declared_licenses(cache, "org.example", "child", "1"))
            parent.write_text("<project><licenses><license><name>Apache-2.0</name></license></licenses></project>")
            self.assertEqual(["Apache-2.0"], declared_licenses(cache, "org.example", "child", "1"))

    def test_empty_graph_fails(self):
        with self.assertRaises(ValueError):
            inventory([], Path("."))


if __name__ == "__main__":
    unittest.main()
