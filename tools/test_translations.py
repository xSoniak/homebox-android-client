# SPDX-FileCopyrightText: 2027 HomeBox Android Client contributors
# SPDX-License-Identifier: AGPL-3.0-or-later

from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from translations import check


class TranslationTest(unittest.TestCase):
    def setUp(self):
        tmp = TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.partial = '<string name="count">%1$d</string>'
        self.full = self.partial + '<string name="save">Save</string>'
        self.write("", self.full)
        self.write("-pl", self.full)

    def write(self, suffix, xml):
        folder = self.root / ("values" + suffix)
        folder.mkdir(exist_ok=True)
        (folder / "strings.xml").write_text(f"<resources>{xml}</resources>")

    def test_partial(self):
        self.write("-pt-rBR", self.partial)
        with redirect_stdout(StringIO()) as out:
            check(self.root)
        self.assertIn("pt-rBR: missing save", out.getvalue())

    def test_missing_english(self):
        self.write("", self.partial)
        with redirect_stdout(StringIO()), self.assertRaises(ValueError):
            check(self.root)

    def test_invalid(self):
        for suffix, value in [("-pl", self.partial), ("-de", self.partial.replace("$d", "$s")),
                              ("-de", '<string name="count"></string>'),
                              ("-de", '<plurals name="count"><item quantity="one">1</item></plurals>')]:
            with self.subTest(value=value), redirect_stdout(StringIO()):
                self.write("-pl", self.full)
                self.write(suffix, value)
                with self.assertRaises(ValueError):
                    check(self.root)
