"""Bounded infrastructure queries; application assertions are never retried."""
from pathlib import Path
import subprocess


def app_container(identity, bundle='com.codelink.ios'):
    command = ['xcrun', 'simctl', 'get_app_container', identity, bundle, 'data']
    # Fresh Intel simulator services can be busy after installation. Query once
    # before launch, and retry only a timed-out, read-only simctl request.
    for attempt in range(2):
        try:
            result = subprocess.run(command, capture_output=True, text=True, check=True, timeout=120)
            path = Path(result.stdout.strip())
            if not path.is_absolute() or not path.is_dir():
                raise ValueError('simctl returned an invalid application data directory: ' + result.stdout)
            return path
        except subprocess.TimeoutExpired:
            if attempt == 1:
                raise
            print('Simulator container query timed out; retrying read-only query once', flush=True)
    raise AssertionError('Unreachable')
