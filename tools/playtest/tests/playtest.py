"""Helpers for the playtests: RCON and checks. See ../README.md.

Each test script starts with `from playtest import *`.
"""
import re
import socket
import struct
import sys
import time
from pathlib import Path

TESTS = Path(__file__).resolve().parent
TOOLS = TESTS.parent
ROOT = TOOLS.parent.parent
RCON_PORT = 25577

sys.stdout.reconfigure(line_buffering=True)

_passed = 0
_failed = []


# ------------------------------------------------------------------ RCON
def _connect():
    password = (ROOT / "run-test/.playtest/rcon").read_text().strip()
    sock = socket.create_connection(("127.0.0.1", RCON_PORT))
    _send(sock, 3, password)
    _receive(sock)
    return sock


def _send(sock, kind, body):
    data = body.encode()
    sock.sendall(struct.pack("<iii", 10 + len(data), 7, kind) + data + b"\0\0")


def _read(sock, n):
    buf = b""
    while len(buf) < n:
        chunk = sock.recv(n - len(buf))
        if not chunk:
            raise ConnectionError("rcon closed")
        buf += chunk
    return buf


def _receive(sock):
    (n,) = struct.unpack("<i", _read(sock, 4))
    packet = _read(sock, n)
    return packet[8:n - 2]


_sock = _connect()


def r(*commands):
    """Runs server commands; returns their output, one line per command, without colour codes."""
    out = []
    for command in commands:
        _send(_sock, 2, command)
        text = b""
        while True:
            part = _receive(_sock)
            text += part
            if len(part) < 4096:
                break
        out.append(text.decode("utf-8", "replace"))
    text = "\n".join(out)
    text = re.sub(r"§.", "", text)
    return re.sub(r"\x1b\[[\d;]*m", "", text)


def num(text, pattern, cast=float):
    """The first group of pattern in text (from r), as a number, or None."""
    m = re.search(pattern, text)
    return cast(m.group(1)) if m else None


# ------------------------------------------------------------------ checks
def nap(seconds):
    time.sleep(seconds)


def sect(name):
    print(f"\n== {name}")


def ok(cond, name, detail=""):
    global _passed
    if cond:
        _passed += 1
        print(f"ok   {name} {detail}")
    else:
        _failed.append(f"{name} {detail}")
        print(f"FAIL {name} {detail}")


def summary():
    print(f"\nPASS {_passed} FAIL {len(_failed)}")
    for f in _failed:
        print(f"  - {f}")
    return 1 if _failed else 0


# ------------------------------------------------------------------ reading the world
def cnt(query):
    """How many entities match query."""
    return num(r(f"execute if entity {query}"), r"(?i)count: (\d+)", int) or 0
