"""Mob stacking with a real player: sword kills and Sweeping Edge, /stonks stack info, and the items that
split one mob off a stack (name tag, shears, lead).

Run with the playtest server and client up (tools/playtest/server, then tools/playtest/client). It edits
run-test/plugins/StonksMC/config.yml (so /summon'ed mobs stack) and puts it back at the end.
"""
from playtest import *

CONFIG = ROOT / "run-test/plugins/StonksMC/config.yml"
Y = -60  # standing height on the flat test world
Z = 208  # away from stacking.py's spots
SPOT = iter(range(24, 700, 48))

if not online():
    sys.exit(f"{P} is not online: start the client first (tools/playtest/client).")

original_config = CONFIG.read_text()


def configure():
    # /summon (COMMAND) mobs stack. LevelledMobs, if installed, is left out: it gives mobs gear and levels,
    # which would keep these stacks apart.
    c = original_config.replace("spawn-reasons: [NATURAL,", "spawn-reasons: [COMMAND, NATURAL,", 1)
    c = c.replace("levelledmobs-support: auto", "levelledmobs-support: false")
    c = c.replace("equipment: true", "equipment: false")
    CONFIG.write_text(c)
    r("stonks reload")


def clear():
    """Removes every mob, whole stacks at a time (falling out of the world kills a whole stack)."""
    for _ in range(5):
        r("execute as @e[type=!player,type=!item,type=!text_display] run damage @s 100000 minecraft:out_of_world")
        if cnt("@e[type=!player,type=!item,type=!text_display]") == 0:
            break
        nap(0.2)
    r("kill @e[type=item]")


def stand(kind, n, nbt=""):
    """Summons n still mobs (one stack) at a new spot, with the player 2 blocks north looking at them.
    Returns the selector for mobs of that kind there."""
    x = next(SPOT)
    r(f"tp {P} {x + 0.5} {Y} {Z - 1.5} 0 {25 if kind != 'zombie' else 20}")
    nap(0.5)
    tags = "NoAI:1b,PersistenceRequired:1b" + ("," + nbt if nbt else "")
    for _ in range(n):
        r(f"summon {kind} {x + 0.5} {Y} {Z + 0.5} {{{tags}}}")
    nap(0.5)
    return f"@e[type={kind},x={x + 0.5},y={Y},z={Z + 0.5},distance=..3]"


def one(sel):
    return sel[:-1] + ",limit=1]"


def weak(sel):
    """Sets the stack to 1 health, so any hit kills."""
    r(f"execute as {sel} run data merge entity @s {{Health:1f}}")


# ------------------------------------------------------------------ setup
r("time set midnight", "weather clear", "gamerule spawn_mobs false", "difficulty easy",
  f"gamemode survival {P}", f"effect give {P} minecraft:resistance infinite 4 true",
  f"effect give {P} minecraft:saturation infinite 0 true", f"forceload add 0 {Z - 16} 700 {Z + 16}")
configure()
clear()

try:
    sect("a sword hit takes one")
    s = stand("zombie", 10)
    ok(cnt(s) == 1 and size(one(s)) == 10, "10 zombies stack", f"count {cnt(s)} size {size(one(s))}")
    hold("minecraft:iron_sword")
    weak(s)
    lc()
    ok(cnt(s) == 1 and size(one(s)) == 9, "one hit, 9 left", f"count {cnt(s)} size {size(one(s))}")

    sect("Sweeping Edge III takes four")
    hold("minecraft:diamond_sword[enchantments={sweeping_edge:3}]")
    weak(s)
    lc()
    ok(cnt(s) == 1 and size(one(s)) == 5, "one hit, 5 left", f"count {cnt(s)} size {size(one(s))}")
    weak(s)
    lc()
    ok(cnt(s) == 1 and size(one(s)) == 1, "the next hit, 1 left", f"count {cnt(s)} size {size(one(s))}")

    sect("/stonks stack info looks at the stack")
    s = stand("pig", 7)
    out = r(f"execute as {P} at @s run stonks stack info")
    ok("x7" in out and "max 50" in out, "info names the stack", out.strip()[-120:])
    r(f"execute as {P} at @s run tp @s ~ ~ ~ 180 0")
    out = r(f"execute as {P} at @s run stonks stack info")
    ok("Look at a mob" in out, "looking away", out.strip()[-60:])

    sect("a name tag names one")
    s = stand("zombie", 5)
    hold('minecraft:name_tag[custom_name="Bob"]')
    rc()
    named = cnt(s[:-1] + ",name=Bob]")
    ok(cnt(s) == 2 and named == 1, "one zombie named Bob, split off", f"count {cnt(s)} named {named}")
    ok(size(s[:-1] + ",name=Bob]") == 1 and size(s[:-1] + ",name=!Bob,limit=1]") == 4, "Bob alone, 4 in the stack",
       f"Bob {size(s[:-1] + ',name=Bob]')} stack {size(s[:-1] + ',name=!Bob,limit=1]')}")
    nap(2.5)  # a merge-task run
    ok(cnt(s) == 2, "Bob stays out of the stack", f"count {cnt(s)}")

    sect("shears shear one sheep")
    s = stand("sheep", 6)
    hold("minecraft:shears")
    r("kill @e[type=item]")
    rc()
    nap(0.5)
    sheared = cnt(s[:-1] + ",nbt={Sheared:1b}]")
    ok(cnt(s) == 2 and sheared == 1, "one sheep sheared, split off", f"count {cnt(s)} sheared {sheared}")
    ok(size(s[:-1] + ",nbt={Sheared:0b},limit=1]") == 5, "5 woolly sheep still stacked",
       f"size {size(s[:-1] + ',nbt={Sheared:0b},limit=1]')}")
    wool = items("white_wool")
    ok(1 <= wool <= 3, "one sheep's wool", f"wool {wool}")

    sect("a lead leashes one cow")
    s = stand("cow", 4)
    hold("minecraft:lead")
    rc()
    nap(0.5)
    leashed = cnt(s[:-1] + ",nbt={leash:{}}]")
    ok(cnt(s) == 2 and leashed == 1, "one cow leashed, split off", f"count {cnt(s)} leashed {leashed}")
    ok(size(s[:-1] + ",nbt=!{leash:{}},limit=1]") == 3, "3 cows still stacked",
       f"size {size(s[:-1] + ',nbt=!{leash:{}},limit=1]')}")
finally:
    clear()
    r(f"clear {P}", f"effect clear {P}", f"forceload remove 0 {Z - 16} 700 {Z + 16}")
    CONFIG.write_text(original_config)
    r("stonks reload")

sys.exit(summary())
