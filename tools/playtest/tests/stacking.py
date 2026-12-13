"""Stacking, by RCON only: mob merging, traits, caps, deaths and drops, mobs.yml overrides, AI; item stacking;
spawner labels.

Run with the playtest server up (tools/playtest/server). It edits run-test/plugins/StonksMC/config.yml and
mobs.yml (so /summon'ed mobs stack) and puts them back at the end. Pass --levelledmobs when a LevelledMobs
jar is in run-test/plugins/.
"""
import math
import sys

from playtest import *

PLUGIN = ROOT / "run-test/plugins/StonksMC"
CONFIG = PLUGIN / "config.yml"
MOBS = PLUGIN / "mobs.yml"
LEVELLED = "--levelledmobs" in sys.argv
Y = -60  # standing height on the flat test world
Z = 8
SPOT = iter(range(24, 1000, 48))  # each test gets its own spot, chunks apart

if not LEVELLED and any(p.name.startswith("LevelledMobs") and p.suffix == ".jar" for p in (ROOT / "run-test/plugins").iterdir()):
    sys.exit("LevelledMobs is installed: it gives mobs gear and health, so the core checks don't hold.\n"
             "Run with --levelledmobs, or move the LevelledMobs jar out of run-test/plugins/ and restart.")

original_config = CONFIG.read_text()
original_mobs = MOBS.read_text()


def configure(config=lambda c: c, mobs=""):
    """Applies the test settings: /summon (COMMAND) mobs stack, plus any changes given."""
    c = original_config.replace("spawn-reasons: [NATURAL,", "spawn-reasons: [COMMAND, NATURAL,", 1)
    if not LEVELLED:
        c = c.replace("levelledmobs-support: auto", "levelledmobs-support: false")
    else:
        # Vanilla arms some zombies at random; only the level should keep stacks apart here.
        c = c.replace("equipment: true", "equipment: false")
    CONFIG.write_text(config(c))
    MOBS.write_text(original_mobs + "\n" + mobs)
    r("stonks reload")


def spot():
    return next(SPOT)


def clear():
    """Removes every mob, whole stacks at a time (falling out of the world kills a whole stack)."""
    for _ in range(5):
        r("execute as @e[type=!player,type=!item,type=!text_display] run damage @s 100000 minecraft:out_of_world")
        if cnt("@e[type=!player,type=!item,type=!text_display]") == 0:
            break
        nap(0.2)
    r("kill @e[type=item]")


def summon(kind, x, n=1, nbt=""):
    for _ in range(n):
        r(f"summon {kind} {x} {Y} {Z} {nbt}".rstrip())


def sel(kind, x, extra=""):
    return f"@e[type={kind},x={x},y={Y},z={Z},distance=..8{extra}]"


def stack_sizes(kind, x):
    """Stack sizes of every matching mob near x, largest first (reads each one by its UUID)."""
    uuids = []
    out = r(f"execute as {sel(kind, x)} run data get entity @s UUID")
    for m in re.finditer(r"\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]", out):
        uuids.append(m.groups())
    res = []
    for u in uuids:
        target = f"@e[nbt={{UUID:[I;{','.join(u)}]}},limit=1]"
        res.append(size(target))
    return sorted(res, reverse=True)


def stacks(kind, x):
    """(size, LevelledMobs level or None) of every matching mob near x, largest first."""
    out = r(f"execute as {sel(kind, x)} run data get entity @s UUID")
    res = []
    for u in re.findall(r"\[I; (-?\d+), (-?\d+), (-?\d+), (-?\d+)\]", out):
        target = f"@e[nbt={{UUID:[I;{','.join(u)}]}},limit=1]"
        level = num(r(f'data get entity {target} BukkitValues."levelledmobs:level"'), r"entity data: (\d+)", int)
        res.append((size(target), level))
    return sorted(res, key=lambda t: -t[0])


# ------------------------------------------------------------------ setup
# Players in spectator: mobs far from any other player despawn, and the spots reach 1000 blocks out.
r("time set midnight", "weather clear", "gamerule spawn_mobs false", "forceload add 0 0 1000 15", "gamemode spectator @a")
configure()
clear()

try:
    if not LEVELLED:
        sect("merging on spawn")
        x = spot()
        summon("zombie", x, 10)
        nap(0.5)
        ok(cnt(sel("zombie", x)) == 1, "10 zombies make one entity", f"count {cnt(sel('zombie', x))}")
        ok(size(sel("zombie", x, ",limit=1")) == 10, "stack size 10", f"size {size(sel('zombie', x, ',limit=1'))}")
        name = r(f"data get entity {sel('zombie', x, ',limit=1')} CustomName")
        ok("x10" in name, "label shows x10 above the mob", name.strip()[-80:])
        visible = r(f"data get entity {sel('zombie', x, ',limit=1')} CustomNameVisible")
        ok("1b" in visible, "label always visible", visible.strip()[-20:])

        sect("death: one at a time")
        r(f"kill {sel('zombie', x)}")
        nap(0.5)
        ok(cnt(sel("zombie", x)) == 1 and size(sel("zombie", x, ",limit=1")) == 9, "/kill takes one, 9 left",
           f"count {cnt(sel('zombie', x))} size {size(sel('zombie', x, ',limit=1'))}")
        name = r(f"data get entity {sel('zombie', x, ',limit=1')} CustomName")
        ok("x9" in name, "label updates to x9", name.strip()[-80:])
        hp = num(r(f"data get entity {sel('zombie', x, ',limit=1')} Health"), r"data: ([\d.]+)f")
        ok(hp == 20, "survivor at full health", f"health {hp}")

        sect("death: a fall kills the whole stack, drops scale")
        x = spot()
        summon("sheep", x, 10, "{Color:14}")
        nap(0.5)
        ok(size(sel("sheep", x, ",limit=1")) == 10, "10 red sheep stack")
        r("kill @e[type=item]")
        r(f"damage {sel('sheep', x, ',limit=1')} 1000 minecraft:fall")
        nap(1.0)
        ok(cnt(sel("sheep", x)) == 0, "fall killed every sheep", f"count {cnt(sel('sheep', x))}")
        wool = items("red_wool")
        ok(wool >= 10, "a red wool per sheep", f"wool {wool}")

        sect("chickens lay for the stack, at most half of it")
        x = spot()
        r("kill @e[type=item]")
        summon("chicken", x, 7, "{EggLayTime:40}")
        nap(4)
        ok(size(sel("chicken", x, ",limit=1")) == 7, "7 chickens stack")
        eggs = items("egg")
        ok(eggs == 4, "a stack of 7 lays 4 eggs", f"eggs {eggs}")
        clear()
        configure(lambda c: c.replace("lay-whole-stack: true", "lay-whole-stack: false"))
        summon("chicken", x, 7, "{EggLayTime:40}")
        nap(4)
        eggs = items("egg")
        ok(eggs == 1, "lay-whole-stack false: one egg", f"eggs {eggs}")
        clear()
        configure()

        sect("loose animals in love breed, even past the chunk cap")
        x = spot()
        summon("chicken", x, 1, "{InLove:600}")
        r(f"summon chicken {x + 1} {Y} {Z} {{InLove:600}}")
        for i in range(6):  # 8 chickens in the chunk: the cap
            r(f'summon chicken {x + 4} {Y} {Z + i - 3} {{NoAI:1b,CustomName:"c{i}"}}')
        nap(10)
        babies = re.findall(r"data: -\d+", r(f"execute as {sel('chicken', x)} run data get entity @s Age"))
        ok(len(babies) == 1, "the pair didn't merge and their baby spawned past the cap",
           f"babies {len(babies)} sizes {stack_sizes('chicken', x)}")
        clear()

        sect("survivors keep their traits")
        x = spot()
        summon("sheep", x, 3, "{Color:11}")
        nap(0.5)
        r(f"kill {sel('sheep', x)}")
        nap(0.5)
        color = num(r(f"data get entity {sel('sheep', x, ',limit=1')} Color"), r"data: (\d+)b", int)
        ok(color == 11 and size(sel("sheep", x, ",limit=1")) == 2, "blue survivor of 2", f"color {color}")

        sect("traits keep stacks apart")
        x = spot()
        summon("zombie", x, 3)
        summon("zombie", x, 3, "{IsBaby:1b}")
        nap(0.5)
        ok(cnt(sel("zombie", x)) == 2, "babies and adults stack apart", f"count {cnt(sel('zombie', x))}")
        x = spot()
        summon("sheep", x, 2, "{Color:14}")
        summon("sheep", x, 2, "{Color:11}")
        nap(0.5)
        ok(cnt(sel("sheep", x)) == 2, "red and blue sheep stack apart", f"count {cnt(sel('sheep', x))}")

        sect("max size (mobs.yml: SLIME 10)")
        x = spot()
        summon("slime", x, 12, "{Size:0}")
        nap(0.5)
        got = stack_sizes("slime", x)
        ok(got == [10, 2], "12 slimes make 10 + 2", f"sizes {got}")

        sect("chunk cap (8 stacks)")
        x = spot()
        for color in range(10):
            summon("sheep", x, 1, f"{{Color:{color}}}")
        nap(0.5)
        ok(cnt(sel("sheep", x)) == 8, "10 colours, only 8 stacks in the chunk", f"count {cnt(sel('sheep', x))}")

        sect("spawn reasons: bred and mixed mobs stack, spawner mobs keep apart")
        x = spot()

        def place(at, reason):
            """A still cow at x+at whose spawn reason is reason (/summon always gives COMMAND)."""
            r(f'summon cow {x + at} {Y} {Z} {{NoAI:1b,Tags:["probe"]}}',
              f'data modify entity @e[tag=probe,limit=1] "Paper.SpawnReason" set value "{reason}"',
              "tag @e[tag=probe] remove probe")

        place(0, "BREEDING")
        place(2, "BREEDING")
        place(16, "CHUNK_GEN")
        place(17, "NATURAL")
        place(18, "BREEDING")
        place(32, "SPAWNER")
        place(33, "NATURAL")
        nap(5)  # the merge task, not a spawn, has to stack these
        cows = lambda at: f"@e[type=cow,x={x + at},y={Y},z={Z},distance=..3]"
        ok(cnt(cows(1)) == 1 and size(cows(1)[:-1] + ",limit=1]") == 2, "two bred cows stack", f"count {cnt(cows(1))}")
        ok(cnt(cows(17)) == 1 and size(cows(17)[:-1] + ",limit=1]") == 3, "chunk-gen, natural and bred cows stack together",
           f"count {cnt(cows(17))}")
        ok(cnt(cows(32.5)) == 2, "a spawner cow stays apart from a natural one", f"count {cnt(cows(32.5))}")

        sect("merge task joins stacks that meet")
        x = spot()
        configure(lambda c: c.replace("merge-radius: 6.0", "merge-radius: 2.0"))
        summon("cow", x, 3)
        r(f"summon cow {x + 4} {Y} {Z}")
        r(f"summon cow {x + 4} {Y} {Z}")
        nap(0.5)
        ok(cnt(sel("cow", x)) == 2, "two stacks 4 apart", f"count {cnt(sel('cow', x))}")
        r(f"tp {sel('cow', x, ',sort=furthest,limit=1')} {x} {Y} {Z}")
        nap(3)
        got = stack_sizes("cow", x)
        ok(got == [5], "they merge into one of 5", f"sizes {got}")
        configure()

        sect("split command")
        r(f"execute positioned {x} {Y} {Z} run stonks stack split 5")
        ok(cnt(sel("cow", x)) == 5, "split into 5 cows", f"count {cnt(sel('cow', x))}")

        sect("mobs.yml override, applied by /stonks reload")
        clear()
        configure(mobs="ZOMBIE:\n  max-size: 3\n  death-causes: { FALL: one }\n")
        x = spot()
        summon("zombie", x, 5)
        nap(0.5)
        got = stack_sizes("zombie", x)
        ok(got == [3, 2], "zombie max-size 3: 5 make 3 + 2", f"sizes {got}")
        r(f"damage {sel('zombie', x, ',sort=nearest,limit=1')} 1000 minecraft:fall")
        nap(0.5)
        ok(sum(stack_sizes("zombie", x)) == 4, "zombie FALL: one", f"sizes {stack_sizes('zombie', x)}")

        sect("min-to-stack (mobs.yml: ZOMBIE 4)")
        configure(mobs="ZOMBIE:\n  min-to-stack: 4\n")
        x = spot()
        summon("zombie", x, 3)
        nap(2.5)  # past a merge-task run too
        ok(cnt(sel("zombie", x)) == 3, "3 zombies stay apart", f"count {cnt(sel('zombie', x))}")
        summon("zombie", x, 1)
        nap(2.5)
        got = stack_sizes("zombie", x)
        ok(got == [4], "the 4th makes a stack of 4", f"sizes {got}")
        summon("zombie", x, 1)
        nap(0.5)
        got = stack_sizes("zombie", x)
        ok(got == [5], "a 5th joins the stack", f"sizes {got}")
        r(f"kill {sel('zombie', x)}")
        r(f"kill {sel('zombie', x)}")
        nap(0.5)
        summon("zombie", x, 1)
        nap(0.5)
        got = stack_sizes("zombie", x)
        ok(got == [4], "a stack shrunk below the minimum still takes new mobs", f"sizes {got}")
        configure()

        sect("AI off on stacks")
        configure(lambda c: c.replace("disable: false", "disable: true").replace("spawn-reasons: [SPAWNER, TRIAL_SPAWNER]", "spawn-reasons: [COMMAND]"))
        x = spot()
        summon("zombie", x, 2)
        nap(0.5)
        idle = r(f'data get entity {sel("zombie", x, ",limit=1")} BukkitValues."stonksmc:idle"')
        ok("1b" in idle, "stack of 2 marked idle", idle.strip()[-30:])
        tag = r(f"data get entity {sel('zombie', x, ',limit=1')} CustomName.extra[-1]")
        ok("idle" in tag, "label shows (idle)", tag.strip()[-80:])
        configure()

        sect("text-display label (the mode used with LevelledMobs)")
        configure(lambda c: c.replace("mode: auto", "mode: text-display"))
        x = spot()
        summon("pig", x, 3)
        nap(0.5)
        labels = f"@e[type=text_display,x={x},y={Y},z={Z},distance=..8]"
        ok(cnt(labels) == 1, "one text display rides the stack", f"count {cnt(labels)}")
        text = r(f"data get entity {labels[:-1]},limit=1] text.extra[0]")
        ok("x3" in text, "it reads x3", text.strip()[-60:])
        name = r(f"data get entity {sel('pig', x, ',limit=1')} CustomName")
        ok("x3" not in name, "the pig's own name is left free", name.strip()[-60:])
        r(f"kill {sel('pig', x)}")
        nap(0.5)
        text = r(f"data get entity {labels[:-1]},limit=1] text.extra[0]")
        ok(cnt(labels) == 1 and "x2" in text, "after a death, one label reading x2", f"count {cnt(labels)} {text.strip()[-40:]}")
        configure()

        sect("item stacking: past the stack size, up to 128")
        x = spot()
        drop = lambda item, n, at=0: r(f'summon item {x + at + 0.5} {Y} {Z + 0.5} {{Item:{{id:"minecraft:{item}",count:{n}}}}}')
        here = lambda item, at=0: f'@e[type=item,x={x + at + 0.5},y={Y},z={Z + 0.5},distance=..3,nbt={{Item:{{id:"minecraft:{item}"}}}}]'
        for _ in range(3):
            drop("cobblestone", 64)
        nap(0.5)
        totals = sorted((int(n) for n in re.findall(r"text: \"x(\d+)\"", r(f"execute as {here('cobblestone')} run data get entity @s CustomName.extra[0]"))), reverse=True)
        ok(cnt(here("cobblestone")) == 2 and items("cobblestone") == 192, "3 x 64 cobblestone make 2 items, none lost",
           f"count {cnt(here('cobblestone'))} total {items('cobblestone')}")
        ok(totals == [128, 64], "labelled x128 and x64", f"labels {totals}")
        for _ in range(5):
            drop("iron_sword", 1, 8)
        nap(0.5)
        ok(cnt(here("iron_sword", 8)) == 1 and items("iron_sword") == 5, "5 swords make one item",
           f"count {cnt(here('iron_sword', 8))} total {items('iron_sword')}")
        drop("diamond", 3, 16)
        nap(0.5)
        name = r(f"data get entity {here('diamond', 16)[:-1]},limit=1] CustomName.extra[0]")
        ok("x3" in name, "a vanilla stack of 3 is labelled too", name.strip()[-40:])

        sect("item stacking: merge task, hopper takes it all")
        x = spot()
        r("kill @e[type=item]")
        drop("cobblestone", 64)
        drop("cobblestone", 20, 5)
        nap(0.5)
        ok(cnt(here("cobblestone", 2)) == 2, "two items 5 apart", f"count {cnt(here('cobblestone', 2))}")
        r(f"tp {here('cobblestone', 5)[:-1]},limit=1] {x + 1.5} {Y} {Z + 0.5}")
        nap(2)
        ok(cnt(here("cobblestone", 2)) == 1 and items("cobblestone") == 84, "they merge into one of 84",
           f"count {cnt(here('cobblestone', 2))} total {items('cobblestone')}")
        r(f"setblock {x + 12} {Y - 1} {Z} hopper", f"setblock {x + 12} {Y - 2} {Z} chest")
        for _ in range(2):
            drop("cobblestone", 64, 12)
        nap(0.3)
        r(f"tp {here('cobblestone', 2)[:-1]},limit=1] {x + 12.5} {Y} {Z + 0.5}")
        nap(25)
        held_in = 0
        for block, slots in ((f"{x + 12} {Y - 1} {Z}", 5), (f"{x + 12} {Y - 2} {Z}", 27)):
            for slot in range(slots):
                held_in += num(r(f"data get block {block} Items[{slot}].count"), r"block data: (\d+)", int) or 0
        ok(cnt(here("cobblestone", 12)) == 0 and held_in == 212, "the hopper took all 212", f"left {items('cobblestone')} taken {held_in}")
        r(f"setblock {x + 12} {Y - 1} {Z} air", f"setblock {x + 12} {Y - 2} {Z} air")

        sect("spawner stacking: label")
        x = spot()
        r(f'setblock {x} {Y} {Z} spawner{{SpawnData:{{entity:{{id:"minecraft:zombie"}}}}}}',
          f'data merge block {x} {Y} {Z} {{PublicBukkitValues:{{"stonksmc:spawner_stack":5}}}}', "stonks reload")
        labels = f"@e[type=text_display,x={x + 0.5},y={Y + 1},z={Z + 0.5},distance=..1]"
        text = r(f"data get entity {labels[:-1]},limit=1] text.extra[0]")
        ok(cnt(labels) == 1 and "x5" in text, "a stack of 5 spawners has a label reading x5", f"count {cnt(labels)} {text.strip()[-40:]}")
        r(f"setblock {x} {Y} {Z} air")

    if LEVELLED:
        labels = lambda x: f"@e[type=text_display,x={x},y={Y},z={Z},distance=..8]"

        sect("LevelledMobs: only the same level stacks")
        x = spot()
        # NoAI so the stacks stay put while they wait for their levels. 6 spawns stay under the chunk cap of 8:
        # until they have levels and merge, each one counts as a stack.
        summon("zombie", x, 6, "{NoAI:1b}")
        nap(0.5)
        ok(cnt(sel("zombie", x)) == 6, "no merging at spawn (levels come after)", f"count {cnt(sel('zombie', x))}")
        nap(5)
        got = stacks("zombie", x)
        levels = [lv for _, lv in got]
        ok(all(lv is not None for lv in levels), "every stack has a level", f"stacks {got}")
        ok(len(set(levels)) == len(levels), "one stack per level", f"stacks {got}")
        ok(sum(n for n, _ in got) == 6, "no mobs lost", f"stacks {got}")
        ok(cnt(labels(x)) == sum(1 for n, _ in got if n > 1), "a text-display label on each stack",
           f"labels {cnt(labels(x))}")
        name = r(f"execute as {sel('zombie', x)} run data get entity @s CustomName")
        ok("x" not in name.replace("Found no elements matching CustomName", ""), "mob names left to LevelledMobs", name[-60:])

        sect("LevelledMobs: level tolerance, survivors keep their level")
        configure(lambda c: c.replace("level-tolerance: 0", "level-tolerance: 100"))
        x = spot()
        summon("zombie", x, 6, "{NoAI:1b}")
        nap(5)
        got = stacks("zombie", x)
        ok(len(got) == 1 and got[0][0] == 6, "6 zombies of any level make one stack", f"stacks {got}")
        text = r(f"data get entity {labels(x)[:-1]},limit=1] text.extra[0]")
        ok("x6" in text, "its label reads x6", text.strip()[-40:])
        level = got[0][1] if got else None
        r(f"kill {sel('zombie', x)}")
        nap(0.5)
        got = stacks("zombie", x)
        ok(got == [(5, level)], "survivor of 5 keeps the level", f"stacks {got} level {level}")
        ok(cnt(labels(x)) == 1, "one label after the death", f"labels {cnt(labels(x))}")

        sect("LevelledMobs: hostile stacks show the front mob's health")
        label = f"{labels(x)[:-1]},limit=1]"
        mob = sel("zombie", x, ",limit=1")
        hp = lambda: num(r(f"data get entity {mob} Health"), r"data: ([\d.]+)f")
        # The server shortens nested text in `data get`, so each part of the label is read on its own.
        label_text = lambda: " ".join(r(f"data get entity {label} text.extra[{i}]{sub}")
                                     for i in range(5) for sub in ("", ".extra[0]", ".extra[1]"))
        text = label_text()
        full = hp()
        ok("ꓧꓑ" in text and f"{math.ceil(full)}" in text, "label shows the survivor's health", f"hp {full}")
        r(f"damage {mob} 3 minecraft:generic")
        nap(0.5)
        text = label_text()
        ok(f"{math.ceil(hp())}" in text and hp() < full, "health updates after a hit", f"hp {hp()}")

        sect("LevelledMobs: drops multiply for levelled stacks")
        x = spot()
        summon("sheep", x, 6, "{Color:14,NoAI:1b}")
        nap(5)
        got = stacks("sheep", x)
        ok(len(got) == 1 and got[0][0] == 6, "6 levelled sheep stack", f"stacks {got}")
        text = " ".join(r(f"data get entity {labels(x)[:-1]},limit=1] text.extra[{i}]") for i in range(6))
        ok("ꓧꓑ" not in text, "passive stacks show no health", text.strip()[-60:])
        r("kill @e[type=item]")
        r(f"damage {sel('sheep', x, ',limit=1')} 1000 minecraft:fall")
        nap(1.0)
        wool = items("red_wool")
        ok(cnt(sel("sheep", x)) == 0 and wool >= 6, "a fall kills all 6, at least a wool each", f"wool {wool}")
        configure()
finally:
    clear()
    CONFIG.write_text(original_config)
    MOBS.write_text(original_mobs)
    r("stonks reload")

sys.exit(summary())
