"""Helpers for the playtests: RCON, the client, and checks. See ../README.md.

Each test script starts with `from playtest import *`.
"""
import re
import socket
import struct
import subprocess
import sys
import time
from pathlib import Path

TESTS = Path(__file__).resolve().parent
TOOLS = TESTS.parent
ROOT = TOOLS.parent.parent
IN = TOOLS / "input"
RCON_PORT = 25577

P = "ClaudeTester"  # the client's player (tools/playtest/client)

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


def size(target):
    """The stack size of one entity (1 if it has none)."""
    out = r(f'data get entity {target} BukkitValues."stonksmc:stack_size"')
    return num(out, r"entity data: (\d+)", int) or 1


def items(item):
    """Total count of an item lying on the ground, with the extra that item stacks hold past their stack size."""
    sel = f'@e[type=item,nbt={{Item:{{id:"minecraft:{item}"}}}}]'
    out = r(f"execute as {sel} run data get entity @s Item.count",
            f'execute as {sel} run data get entity @s BukkitValues."stonksmc:item_extra"')
    return sum(int(n) for n in re.findall(r"entity data: (\d+)", out))


# ------------------------------------------------------------------ the client
def online():
    return P in r("list")


def respawn():
    """Brings back a tester saved dead (a run that ended badly): the client joins on the death screen, whose Respawn
    button (427,284 on the 854x480 screen) wakes after a second. The Return key doesn't press it."""
    for _ in range(8):
        h = num(r(f"data get entity {P} Health"), r"data: ([\d.]+)f")
        if h is None or h > 0:
            return
        nap(2)
        xdo("mousemove 427 284 click 1")
        nap(1)


def xdo(*actions):
    """Sends xdotool actions to the client, e.g. xdo('key e') or xdo('click 1')."""
    subprocess.run([str(IN), *" ".join(actions).split()], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)


def hold(item):
    """Puts item (a /give item, components allowed) in the first hotbar slot and selects it."""
    r(f"clear {P}", f"item replace entity {P} hotbar.0 with {item}")
    xdo("key 1")
    nap(0.3)


def lc():
    """Left click (attack), after waiting out the attack cooldown so it hits in full."""
    nap(1.0)
    xdo("click 1")
    nap(0.5)


def rc():
    """Right click (use)."""
    xdo("click 3")
    nap(0.5)
