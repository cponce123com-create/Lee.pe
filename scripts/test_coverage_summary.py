"""Exercise coverage reporting with partial, malformed and boundary reports."""

from pathlib import Path
import tempfile
import unittest

from coverage_summary import REPORTS, regressions, summarize


class CoverageSummaryTest(unittest.TestCase):
    def test_check_rejects_missing_reports_and_fractional_regressions(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            self.assertEqual(6, len(list(regressions(root))))
            for name, relative, target in REPORTS:
                if target is None:
                    continue
                path = root / relative
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(f'<report><counter type="LINE" covered="{target}" missed="{100-target}"/></report>')
            app = root / "app/build/reports/kover/reportDebug.xml"
            app.write_text('<report><counter type="LINE" covered="379" missed="3808"/></report>')
            self.assertEqual([], list(regressions(root)))
            app.write_text('<report><counter type="LINE" covered="379" missed="3809"/></report>')
            self.assertTrue(next(regressions(root)).startswith("App:"))

    def test_missing_report_is_not_claimed_as_zero_coverage(self):
        with tempfile.TemporaryDirectory() as directory:
            result = summarize(Path(directory))
        self.assertIn("Informe ausente", result)
        self.assertNotIn("0.00%", result)

    def test_root_counters_are_not_summed_with_nested_counters(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            path = root / "data/build/reports/kover/reportDebug.xml"
            path.parent.mkdir(parents=True)
            path.write_text(
                '<report><package><counter type="LINE" covered="100" missed="0"/></package>'
                '<counter type="LINE" covered="1" missed="1"/></report>'
            )
            self.assertIn("| Data | 1 / 2 | 50.00% | 50% | Cumplida |", summarize(root))
            path.write_text('<report><counter type="LINE" covered="0" missed="0"/></report>')
            self.assertIn("Sin líneas medibles", summarize(root))
            path.write_text("truncated xml")
            self.assertIn("Informe inválido", summarize(root))


if __name__ == "__main__":
    unittest.main()
