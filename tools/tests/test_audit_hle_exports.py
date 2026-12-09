import unittest

from tools.audit_hle_exports import scan_source


class HleExportScannerTests(unittest.TestCase):
    def test_classifies_markers_and_ignores_comments_and_string_literals(self):
        sample = r'''
            // EXPORT(int, fake) { return UNIMPLEMENTED(); }
            EXPORT(int, sceMissing) { return UNIMPLEMENTED(); }
            EXPORT(int, sceStub) { STUBBED("UNIMPLEMENTED()"); return 0; }
            EXPORT(int, sceForward) { return CALL_EXPORT(sceTarget); }
            EXPORT(int, sceMaybe) { return 0; }
        '''
        rows = scan_source(sample, "vita3k/modules/SceTest/SceTest.cpp")
        self.assertEqual(
            [(row["name"], row["status"]) for row in rows],
            [
                ("sceMissing", "unimplemented"),
                ("sceStub", "stubbed"),
                ("sceForward", "forwarded"),
                ("sceMaybe", "unclassified"),
            ],
        )

    def test_handles_nested_function_body_braces(self):
        sample = """
            EXPORT(int, sceBody) {
                if (true) { return 1; }
                return 0;
            }
            EXPORT(int, sceNext) { return UNIMPLEMENTED(); }
        """
        rows = scan_source(sample)
        self.assertEqual([row["name"] for row in rows], ["sceBody", "sceNext"])


if __name__ == "__main__":
    unittest.main()
