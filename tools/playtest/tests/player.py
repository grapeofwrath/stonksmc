"""Stacking with a real player: sword kills and Sweeping Edge, /stonks stack info and the hoe, the items that
split one mob off a stack (name tag, shears, lead), and stacking spawners.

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


def configure(whole=True):
    # /summon (COMMAND) mobs stack. LevelledMobs, if installed, is left out: it gives mobs gear and levels,
    # which would keep these stacks apart.
    c = original_config.replace("spawn-reasons: [NATURAL,", "spawn-reasons: [COMMAND, NATURAL,", 1)
    c = c.replace("levelledmobs-support: auto", "levelledmobs-support: false")
    c = c.replace("equipment: true", "equipment: false")
    if not whole:
        c = c.replace("shear-whole-stack: true", "shear-whole-stack: false")
        c = c.replace("feed-whole-stack: true", "feed-whole-stack: false")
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


LOG = Path.home() / ".local/share/PrismLauncher/instances/stonks-test/minecraft/logs/latest.log"


def chat_mark():
    return LOG.stat().st_size


def chat_since(mark):
    """Chat the client has logged since mark (from chat_mark)."""
    with LOG.open("rb") as f:
        f.seek(mark)
        return "\n".join(l for l in f.read().decode("utf-8", "replace").splitlines() if "[CHAT]" in l)


def held(item):
    """How many of an item the player has."""
    return num(r(f"clear {P} {item} 0"), r"(?i)found (\d+)", int) or 0


def mobs(sel):
    """(size, Age) of each mob matching sel, largest stack first."""
    out = r(f"execute as {sel} run data get entity @s UUID")
    res = []
    for u in re.findall(r"\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]", out):
        target = f"@e[nbt={{UUID:[I;{','.join(u)}]}},limit=1]"
        res.append((size(target), num(r(f"data get entity {target} Age"), r"entity data: (-?\d+)", int)))
    return sorted(res, key=lambda m: -m[0])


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
    ok("breeding" not in out and "in love" not in out, "no breeding state on a fresh stack", out.strip()[-60:])
    r(f"execute as {s} run data merge entity @s {{Age:1300}}")
    out = r(f"execute as {P} at @s run stonks stack info")
    ok(re.search(r"breeding cooldown 1m [0-9]s", out) is not None, "info shows the breeding cooldown", out.strip()[-60:])
    r(f"execute as {s} run data merge entity @s {{Age:0,InLove:600}}")
    out = r(f"execute as {P} at @s run stonks stack info")
    ok("in love" in out, "info shows love mode", out.strip()[-60:])
    r(f"execute as {P} at @s run tp @s ~ ~ ~ 180 0")
    out = r(f"execute as {P} at @s run stonks stack info")
    ok("Look at a mob" in out, "looking away", out.strip()[-60:])

    sect("middle-clicking with a hoe shows the stack")
    s = stand("pig", 4)
    hold("minecraft:wooden_hoe")
    mark = chat_mark()
    xdo("click 2")
    nap(1.0)
    said = chat_since(mark)
    ok("x4" in said and "max 50" in said, "the stack's info in chat", said.strip()[-120:])
    ok(held("wooden_hoe") == 1 and held("pig_spawn_egg") == 0, "the hoe stays in hand")
    hold("minecraft:stick")
    mark = chat_mark()
    xdo("click 2")
    nap(1.0)
    ok("x4" not in chat_since(mark), "not with a stick")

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

    sect("shears shear the whole stack")
    s = stand("sheep", 6)
    hold("minecraft:shears")
    r("kill @e[type=item]")
    rc()
    nap(0.5)
    sheared = cnt(s[:-1] + ",nbt={Sheared:1b}]")
    wool = items("white_wool") + held("white_wool")  # the player picks some up
    ok(cnt(s) == 1 and sheared == 1 and size(one(s)) == 6, "all 6 sheared, still one stack",
       f"count {cnt(s)} sheared {sheared} size {size(one(s))}")
    ok(6 <= wool <= 18, "wool for each sheep", f"wool {wool}")
    damage = num(r(f'data get entity {P} Inventory[0].components."minecraft:damage"'), r"entity data: (\d+)", int)
    ok(damage == 6, "the shears wear once per sheep", f"damage {damage}")
    rc()
    nap(0.5)
    ok(cnt(s) == 1 and size(one(s)) == 6, "shearing again does nothing", f"count {cnt(s)} size {size(one(s))}")

    sect("worn shears shear as many as they can")
    s = stand("sheep", 6)
    hold("minecraft:shears[damage=235]")  # 3 uses left
    rc()
    nap(0.5)
    sheared = s[:-1] + ",nbt={Sheared:1b},limit=1]"
    woolly = s[:-1] + ",nbt={Sheared:0b},limit=1]"
    ok(cnt(s) == 2 and size(sheared) == 3 and size(woolly) == 3, "3 sheared, 3 left woolly",
       f"count {cnt(s)} sheared {size(sheared)} woolly {size(woolly)}")
    ok(held("shears") == 0, "the shears broke")

    sect("feeding adults breeds pairs")
    s = stand("cow", 6)
    hold("minecraft:wheat 4")
    r(f"xp set {P} 0 levels", f"xp set {P} 0 points")
    rc()
    nap(0.5)
    m = mobs(s)
    bred = [k for k, a in m if a and a > 0]
    calves = [k for k, a in m if a and a < 0]
    unfed = [k for k, a in m if a == 0]
    ok(bred == [4] and calves == [2] and unfed == [2],
       "4 cows bred, 2 calves, 2 cows unfed", f"(size, age) {m}")
    ok(held("wheat") == 0, "4 wheat used", f"left {held('wheat')}")
    nap(1.0)
    levels = num(r(f"xp query {P} levels"), r"has (\d+) experience", int) or 0
    points = num(r(f"xp query {P} points"), r"has (\d+) experience", int) or 0
    orbs = cnt("@e[type=experience_orb]")
    ok(levels + points + orbs > 0, "breeding XP", f"levels {levels} points {points} orbs {orbs}")
    rc()
    nap(0.3)
    ok(len(mobs(s)) == 3, "nothing more to feed with an empty hand")

    sect("feeding babies grows them")
    s = stand("cow", 3, "Age:-24000")
    hold("minecraft:wheat 5")
    rc()
    nap(0.5)
    m = mobs(s)
    ok(len(m) == 1 and m[0][0] == 3 and m[0][1] is not None and -24000 < m[0][1] <= -21000, "all 3 calves grew",
       f"(size, age) {m}")
    ok(held("wheat") == 2, "3 wheat used", f"left {held('wheat')}")

    sect("with interactions off, one at a time")
    configure(whole=False)
    s = stand("sheep", 6)
    hold("minecraft:shears")
    r("kill @e[type=item]")
    rc()
    nap(0.5)
    sheared = cnt(s[:-1] + ",nbt={Sheared:1b}]")
    ok(cnt(s) == 2 and sheared == 1, "one sheep sheared, split off", f"count {cnt(s)} sheared {sheared}")
    ok(size(s[:-1] + ",nbt={Sheared:0b},limit=1]") == 5, "5 woolly sheep still stacked",
       f"size {size(s[:-1] + ',nbt={Sheared:0b},limit=1]')}")
    wool = items("white_wool") + held("white_wool")
    ok(1 <= wool <= 3, "one sheep's wool", f"wool {wool}")
    s = stand("cow", 4)
    hold("minecraft:wheat 4")
    rc()
    nap(0.5)
    ok(cnt(s) == 2 and held("wheat") == 3, "one cow fed, split off", f"count {cnt(s)} wheat {held('wheat')}")
    configure()

    sect("a lead leashes one cow")
    s = stand("cow", 4)
    hold("minecraft:lead")
    rc()
    nap(0.5)
    leashed = cnt(s[:-1] + ",nbt={leash:{}}]")
    ok(cnt(s) == 2 and leashed == 1, "one cow leashed, split off", f"count {cnt(s)} leashed {leashed}")
    ok(size(s[:-1] + ",nbt=!{leash:{}},limit=1]") == 3, "3 cows still stacked",
       f"size {size(s[:-1] + ',nbt=!{leash:{}},limit=1]')}")

    sect("spawners stack by right-click")
    x = next(SPOT)
    rules = "custom_spawn_rules:{block_light_limit:[0,15],sky_light_limit:[0,15]}"
    zombie = f'{{entity:{{id:"minecraft:zombie",NoAI:1b}},{rules}}}'
    r(f"tp {P} {x + 0.5} {Y} {Z - 1.5} 0 30",
      f"setblock {x} {Y} {Z} spawner{{SpawnData:{zombie},Delay:32767,RequiredPlayerRange:16}}")
    nap(0.5)
    spawner_size = lambda: num(r(f'data get block {x} {Y} {Z} PublicBukkitValues."stonksmc:spawner_stack"'), r"block data: (\d+)", int) or 1
    label = f"@e[type=text_display,x={x + 0.5},y={Y + 1.2},z={Z + 0.5},distance=..0.5,limit=1]"
    item = 'minecraft:spawner[block_entity_data={id:"minecraft:mob_spawner",SpawnData:{entity:{id:"minecraft:zombie"}}}]'
    hold(item + " 3")
    rc()
    rc()
    ok(spawner_size() == 3 and held("spawner") == 1, "two spawners added: a stack of 3, one left in hand",
       f"size {spawner_size()} held {held('spawner')}")
    text = r(f"data get entity {label} text.extra[0]")
    ok("x3" in text, "label reads x3", text.strip()[-40:])
    hold('minecraft:spawner[block_entity_data={id:"minecraft:mob_spawner",SpawnData:{entity:{id:"minecraft:skeleton"}}}]')
    rc()
    ok(spawner_size() == 3, "a skeleton spawner doesn't join", f"size {spawner_size()}")
    r(f"fill {x - 2} {Y} {Z - 3} {x + 2} {Y + 2} {Z - 1} air replace spawner")
    # How Purpur's silk touch drops a spawner.
    hold('minecraft:spawner[block_entity_data={id:"minecraft:mob_spawner","Purpur.SpawnData":{SpawnData:{entity:{id:"minecraft:zombie"}}}}]')
    rc()
    ok(spawner_size() == 4, "a spawner dropped by Purpur's silk touch joins", f"size {spawner_size()}")
    r(f"fill {x - 2} {Y} {Z - 3} {x + 2} {Y + 2} {Z - 1} air replace spawner")

    sect("a stack of 4 spawns mobs 4 at a time")
    r(f"data merge block {x} {Y} {Z} {{Delay:0,MinSpawnDelay:10,MaxSpawnDelay:10,SpawnCount:1,SpawnRange:2}}")
    nap(3)
    r(f"data merge block {x} {Y} {Z} {{Delay:32767}}")
    nap(0.3)
    zombies = f"@e[type=zombie,x={x + 0.5},y={Y},z={Z + 0.5},distance=..6]"
    got = [k for k, _ in mobs(zombies)]
    ok(sum(got) >= 8 and sum(got) % 4 == 0, "zombies come 4 at a time, as stacks", f"sizes {got}")

    sect("breaking a stack breaks one spawner")
    r(f"gamemode creative {P}")
    hold("minecraft:stick")
    lc()
    nap(0.5)
    r(f"gamemode survival {P}")
    block = r(f"execute if block {x} {Y} {Z} spawner")
    ok("passed" in block.lower() and spawner_size() == 3, "a stack of 3 is left", f"size {spawner_size()} {block.strip()}")
    zombie_type = r(f"data get block {x} {Y} {Z} SpawnData.entity.id")
    ok("zombie" in zombie_type, "still a zombie spawner", zombie_type.strip()[-30:])
    text = r(f"data get entity {label} text.extra[0]")
    ok("x3" in text, "label reads x3", text.strip()[-40:])
    r(f"setblock {x} {Y} {Z} air")
    nap(5.5)
    ok(cnt(label) == 0, "the label goes when /setblock removes the spawner", f"labels {cnt(label)}")

    sect("picking up an item stack takes all of it")
    x = next(SPOT)
    r(f"clear {P}", f"tp {P} {x + 0.5} {Y} {Z + 4.5} 0 30")
    for _ in range(3):
        r(f'summon item {x + 0.5} {Y} {Z + 0.5} {{Item:{{id:"minecraft:cobblestone",count:64}},PickupDelay:20s}}')
    for _ in range(5):
        r(f'summon item {x + 0.5} {Y} {Z + 0.5} {{Item:{{id:"minecraft:iron_sword",count:1}},PickupDelay:20s}}')
    nap(0.5)
    ok(items("cobblestone") == 192 and items("iron_sword") == 5, "192 cobblestone and 5 swords on the ground")
    r(f"tp {P} {x + 0.5} {Y} {Z + 0.5}")
    nap(1.5)
    ok(held("cobblestone") == 192 and held("iron_sword") == 5, "the player picks up all of it",
       f"cobblestone {held('cobblestone')} swords {held('iron_sword')}")
    ok(items("cobblestone") == 0 and items("iron_sword") == 0, "none left on the ground")

    sect("a full inventory takes what fits")
    r(f"clear {P}", f"tp {P} {x + 0.5} {Y} {Z + 4.5} 0 30")
    for slot in range(1, 36):
        r(f"item replace entity {P} container.{slot} with minecraft:stone 64")
    for _ in range(2):
        r(f'summon item {x + 0.5} {Y} {Z + 0.5} {{Item:{{id:"minecraft:cobblestone",count:64}},PickupDelay:20s}}')
    nap(0.5)
    r(f"tp {P} {x + 0.5} {Y} {Z + 0.5}")
    nap(1.5)
    left = f'@e[type=item,x={x + 0.5},y={Y},z={Z + 0.5},distance=..3,limit=1]'
    name = r(f"data get entity {left} CustomName.extra[0]")
    ok(held("cobblestone") == 64 and items("cobblestone") == 64, "64 picked up, 64 left on the ground",
       f"held {held('cobblestone')} ground {items('cobblestone')}")
    ok("x64" in name, "the rest is labelled x64", name.strip()[-40:])
finally:
    clear()
    r(f"clear {P}", f"effect clear {P}", f"forceload remove 0 {Z - 16} 700 {Z + 16}")
    CONFIG.write_text(original_config)
    r("stonks reload")

sys.exit(summary())
