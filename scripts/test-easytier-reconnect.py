"""Local-only smoke test for the EasyTier UDP proxy. No TUN, public peers or admin rights.

Run: python scripts/test-easytier-reconnect.py <directory containing core and cli>
The two receivers stay up. Restart the sender with its old virtual IP and UDP
forwarding rules before the receivers' 180-second mapping timeout.
"""

import json
import os
import socket
import subprocess
import sys
import tempfile
import time
import uuid
from contextlib import ExitStack
from pathlib import Path

HOST = '127.0.0.1'
NET = '10.126.126.'
FLAGS = getattr(subprocess, 'CREATE_NO_WINDOW', 0)


def bound(stack, kind):
    sock = stack.enter_context(socket.socket(socket.AF_INET, kind))
    sock.bind((HOST, 0))
    sock.settimeout(6)
    return sock


def stop(child):
    if child.poll() is None:
        child.terminate()
        try:
            child.wait(timeout=8)
        except subprocess.TimeoutExpired:
            child.kill()
            child.wait(timeout=8)


def wait_for_routes(cli, rpc, children, folder):
    expected = {NET + '1': 'p2p', NET + '2': 'relay(2)', NET + '3': 'Local'}
    deadline = time.monotonic() + 40
    routes = {}
    while time.monotonic() < deadline:
        time.sleep(1)
        if any(child.poll() is not None for child in children):
            raise RuntimeError('A test core exited before becoming ready')
        result = subprocess.run([cli, '-n', 'test-3', '-p', rpc, '-o', 'json', 'peer'],
                                cwd=folder, capture_output=True, timeout=5, creationflags=FLAGS)
        if result.returncode:
            continue
        peers = json.loads(result.stdout)
        routes = {peer['ipv4']: peer['cost'] for peer in peers if peer.get('ipv4')}
        if routes == expected:
            return
    raise TimeoutError(f'Direct and relayed routes were not ready: {routes}')


def run(binaries, transport):
    ext = '.exe' if os.name == 'nt' else ''
    core = binaries / ('easytier-core' + ext)
    cli = binaries / ('easytier-cli' + ext)
    with tempfile.TemporaryDirectory(prefix='mctier-udp-') as tmp, ExitStack() as stack:
        name = 'udp-test-' + uuid.uuid4().hex
        secret = uuid.uuid4().hex
        receivers = [bound(stack, socket.SOCK_DGRAM) for _ in range(2)]
        with ExitStack() as reservations:
            def addr(kind):
                return f'{HOST}:{bound(reservations, kind).getsockname()[1]}'

            kind = socket.SOCK_STREAM if transport == 'tcp' else socket.SOCK_DGRAM
            listeners = [f'{transport}://{addr(kind)}' for _ in range(3)]
            portals = [addr(socket.SOCK_STREAM) for _ in range(3)]
            forwards = [bound(reservations, socket.SOCK_DGRAM).getsockname() for _ in receivers]

        def launch(i):
            folder = Path(tmp) / str(i)
            folder.mkdir(exist_ok=True)
            args = [core, '--disable-env-parsing', '--network-name', name, '--network-secret', secret,
                    '--instance-name', f'test-{i}', '--hostname', f'test-{i}', '--config-dir', folder,
                    '--state-dir', folder, '--rpc-portal', portals[i-1], '--listeners', listeners[i-1],
                    '--ipv4', f'{NET}{i}/24', '--dhcp', 'false', '--no-tun', '--disable-upnp',
                    '--disable-ipv6', '--bind-device', 'false', '--disable-p2p', '--stun-servers',
                    '--tcp-stun-servers', '--disable-tcp-hole-punching', '--disable-udp-hole-punching',
                    '--default-protocol', transport, '--encryption-algorithm', 'aes-256-gcm']
            if i != 1:
                args += ['--peers', listeners[0]]
            if transport == 'udp':
                args += ['--enable-udp-fec']
            if i == 3:
                for j, receiver in enumerate(receivers):
                    args += ['--port-forward', f'udp://{HOST}:{forwards[j][1]}/{NET}{j+1}:{receiver.getsockname()[1]}']
            child = subprocess.Popen(args, cwd=folder, creationflags=FLAGS,
                                     stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            stack.callback(stop, child)
            return child

        hub, relay_target = launch(1), launch(2)
        for stage in ('initial', 'rejoined'):
            sender = launch(3)
            wait_for_routes(cli, portals[2], (hub, relay_target, sender), tmp)
            time.sleep(2)
            for dest, receiver, path in zip(forwards, receivers, ('direct', 'two-hop')):
                with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as client:
                    client.bind((HOST, 0))
                    client.settimeout(6)
                    client.connect(dest)
                    for size in (64, 320, 720, 1160) * 3:
                        request = os.urandom(size)
                        client.send(request)
                        data, source = receiver.recvfrom(2048)
                        if source[0] != HOST or data != request:
                            raise ValueError('Unexpected UDP request')
                        receiver.sendto(data, source)
                        if client.recv(2048) != request:
                            raise ValueError('Unexpected UDP reply')
                print(transport, stage, path, '12/12 UDP replies', flush=True)
            stop(sender)
            if stage == 'initial':
                time.sleep(26)  # Let old routes drain, but not the old UDP mappings.


if __name__ == '__main__':
    if len(sys.argv) != 2:
        raise SystemExit('Usage: python scripts/test-easytier-reconnect.py <binaries-directory>')
    for protocol in ('tcp', 'udp'):
        run(Path(sys.argv[1]).resolve(), protocol)
