import unittest
import autoops_runner


class RunnerResultTests(unittest.TestCase):
    def test_parse_recap_preserves_per_host_status(self):
        output = """
PLAY RECAP *********************************************************************
host_0_web : ok=5 changed=1 unreachable=0 failed=0 skipped=0 rescued=0 ignored=0
host_1_db  : ok=1 changed=0 unreachable=1 failed=0 skipped=0 rescued=0 ignored=0
host_2_api : ok=3 changed=0 unreachable=0 failed=2 skipped=0 rescued=0 ignored=0
"""
        result = autoops_runner.parse_recap(
            output, {"host_0_web": "WEB-1", "host_1_db": "DB-1", "host_2_api": "API-1"}, 2
        )
        self.assertEqual("SUCCEEDED", result["WEB-1"]["status"])
        self.assertTrue(result["WEB-1"]["changed"])
        self.assertEqual("UNREACHABLE", result["DB-1"]["status"])
        self.assertEqual("FAILED", result["API-1"]["status"])

    def test_missing_recap_uses_process_fallback(self):
        result = autoops_runner.parse_recap("connection lost", {"host_0": "WEB-1"}, 1)
        self.assertEqual("FAILED", result["WEB-1"]["status"])


if __name__ == "__main__":
    unittest.main()
