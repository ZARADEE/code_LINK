"""Bounded infrastructure queries; application assertions are never retried."""
from pathlib import Path
import subprocess


def fresh_invitation(admin, host, port, fingerprint):
    """Issue an invitation after cold boot, immediately before each new device."""
    result = admin.action('rotatePairing')
    if not result.get('ok'):
        raise RuntimeError('Cannot refresh simulator pairing invitation')
    state = admin.until(lambda message: message.get('type') == 'state' and
                        bool(message.get('pairing', {}).get('code')))
    pairing = state['pairing']
    if pairing.get('fingerprint') != fingerprint:
        raise ValueError('Host certificate changed during simulator validation')
    return dict(host=host, port=port, pin=fingerprint, code=pairing['code'])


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
