"""Cover simulator query timeout recovery without hiding application failures."""
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

from apple_simulator import app_container


class AppleSimulatorTests(unittest.TestCase):
    def test_container_query_retries_a_timeout_and_returns_existing_directory(self):
        with tempfile.TemporaryDirectory() as folder, patch('apple_simulator.subprocess.run') as run:
            run.side_effect = [subprocess.TimeoutExpired('simctl', 120),
                               subprocess.CompletedProcess([], 0, folder + '\n', '')]
            self.assertEqual(Path(folder), app_container('test-device'))
            self.assertEqual(2, run.call_count)
            self.assertEqual(['xcrun','simctl','get_app_container','test-device','com.codelink.ios','data'], run.call_args.args[0])

    def test_repeated_timeout_is_a_failure(self):
        with patch('apple_simulator.subprocess.run', side_effect=subprocess.TimeoutExpired('simctl', 120)) as run:
            with self.assertRaises(subprocess.TimeoutExpired):
                app_container('test-device')
            self.assertEqual(2, run.call_count)

    def test_install_or_application_errors_are_not_retried(self):
        with patch('apple_simulator.subprocess.run', side_effect=subprocess.CalledProcessError(1, 'simctl')) as run:
            with self.assertRaises(subprocess.CalledProcessError):
                app_container('test-device')
            self.assertEqual(1, run.call_count)

    def test_empty_or_missing_container_cannot_satisfy_render_validation(self):
        for result in ('', 'relative-folder', str(Path(tempfile.gettempdir()) / 'codelink-missing-test-container')):
            with patch('apple_simulator.subprocess.run', return_value=subprocess.CompletedProcess([], 0, result, '')):
                with self.assertRaises(ValueError):
                    app_container('test-device')


if __name__ == '__main__':
    unittest.main()
