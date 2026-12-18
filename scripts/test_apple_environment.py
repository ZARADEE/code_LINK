"""Guard runner label migrations and SDK/runtime mismatches before a full build."""
from pathlib import Path
import unittest

from apple_environment import select_simulator, validate_architecture


def devices(version='18-5'):
    return {'com.apple.CoreSimulator.SimRuntime.iOS-' + version: [
        {'deviceTypeIdentifier': 'com.apple.CoreSimulator.SimDeviceType.' + name,
         'isAvailable': True} for name in ('iPhone-16', 'iPad-Pro-13-inch-M4')]}


class AppleEnvironmentTests(unittest.TestCase):
    def test_workflow_uses_explicit_intel_pool_and_checks_architecture(self):
        workflow = (Path(__file__).resolve().parent.parent / '.github/workflows/apple.yml').read_text(encoding='utf-8')
        # Generic macos labels changed CPU architecture and hit a constrained pool.
        self.assertRegex(workflow, r'(?m)^    runs-on: macos-15-intel\s*$')
        self.assertRegex(workflow, r'(?m)^      CODELINK_EXPECTED_ARCH: x86_64\s*$')
        self.assertLess(workflow.index('run: python3 scripts/apple_environment.py'),
                        workflow.index('uses: actions/setup-dotnet'))

    def test_native_intel_and_arm_are_supported(self):
        for architecture in ('arm64', 'x86_64'):
            validate_architecture(architecture)
            validate_architecture(architecture, architecture)

    def test_changed_runner_architecture_fails_clearly(self):
        with self.assertRaisesRegex(ValueError, 'differs from expected'):
            validate_architecture('arm64', 'x86_64')
        with self.assertRaisesRegex(ValueError, 'Unsupported'):
            validate_architecture('unknown')

    def test_runtime_requires_selected_sdk_and_both_device_families(self):
        runtime, phone, tablet = select_simulator(devices(), '18.5')
        self.assertTrue(runtime.endswith('18-5'))
        self.assertIn('iPhone-', phone['deviceTypeIdentifier'])
        self.assertIn('iPad-', tablet['deviceTypeIdentifier'])
        select_simulator(devices(), '18.5.0')
        with self.assertRaisesRegex(ValueError, 'matches selected Xcode SDK 18.4'):
            select_simulator(devices(), '18.4')

    def test_unavailable_templates_and_other_platforms_cannot_pass(self):
        value = devices()
        templates = next(iter(value.values()))
        templates[1]['isAvailable'] = False
        with self.assertRaisesRegex(ValueError, 'iPhone and iPad'):
            select_simulator(value, '18.5')
        with self.assertRaisesRegex(ValueError, 'No available iOS'):
            select_simulator({'com.apple.CoreSimulator.SimRuntime.tvOS-18-5': templates}, '18.5')


if __name__ == '__main__':
    unittest.main()
