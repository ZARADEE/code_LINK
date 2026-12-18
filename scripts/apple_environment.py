"""Fail early when the selected Apple toolchain cannot run our integration checks."""
import json
import os
from pathlib import Path
import platform
import subprocess
import sys


def version_parts(value):
    parts = [int(p) for p in value.replace('-', '.').split('.')]
    while len(parts) > 1 and parts[-1] == 0:
        parts.pop()
    return tuple(parts)


def select_simulator(devices, sdk):
    """Use the selected SDK's runtime and available iPhone/iPad templates."""
    expected = version_parts(sdk)
    for runtime, templates in devices.items():
        prefix = 'com.apple.CoreSimulator.SimRuntime.iOS-'
        if not runtime.startswith(prefix) or version_parts(runtime[len(prefix):]) != expected:
            continue
        available = [d for d in templates if d.get('isAvailable', False)]
        phone = next((d for d in available if '.iPhone-' in d.get('deviceTypeIdentifier', '')), None)
        tablet = next((d for d in available if '.iPad-' in d.get('deviceTypeIdentifier', '')), None)
        if phone and tablet:
            return runtime, phone, tablet
        raise ValueError('iOS ' + sdk + ' runtime needs available iPhone and iPad templates')
    raise ValueError('No available iOS simulator runtime matches selected Xcode SDK ' + sdk)


def validate_architecture(actual, expected=''):
    if actual not in ('arm64', 'x86_64'):
        raise ValueError('Unsupported Apple build architecture: ' + actual)
    if expected and actual != expected:
        raise ValueError('Runner architecture ' + actual + ' differs from expected ' + expected +
                         '; check the explicit runs-on label in apple.yml')


def command(*args):
    result = subprocess.run(args, capture_output=True, text=True, timeout=60)
    if result.returncode:
        raise RuntimeError(' '.join(args) + ': ' + (result.stderr or result.stdout).strip())
    return result.stdout.strip()


def main():
    out = Path(__file__).resolve().parent.parent / 'dist/apple/build-environment.json'
    out.parent.mkdir(parents=True, exist_ok=True)
    report = {'platform': platform.system(), 'architecture': platform.machine(),
              'expectedArchitecture': os.environ.get('CODELINK_EXPECTED_ARCH', ''),
              'developerDirectory': os.environ.get('DEVELOPER_DIR', '')}
    try:
        if report['platform'] != 'Darwin':
            raise ValueError('Apple builds require macOS with Xcode')
        validate_architecture(report['architecture'], report['expectedArchitecture'])
        report['xcode'] = command('xcodebuild', '-version')
        report['sdks'] = {sdk: command('xcrun', '--sdk', sdk, '--show-sdk-version')
                          for sdk in ('macosx', 'iphoneos', 'iphonesimulator')}
        devices = json.loads(command('xcrun', 'simctl', 'list', 'devices', 'available', '--json'))['devices']
        runtime, phone, tablet = select_simulator(devices, report['sdks']['iphonesimulator'])
        report.update(runtime=runtime, iPhone=phone['deviceTypeIdentifier'], iPad=tablet['deviceTypeIdentifier'], status='success')
    except (ValueError, RuntimeError, OSError, KeyError, subprocess.TimeoutExpired) as error:
        report.update(status='failure', error=str(error))
    out.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
    print(json.dumps(report, indent=2), flush=True)
    return 0 if report['status'] == 'success' else 1


if __name__ == '__main__':
    sys.exit(main())
