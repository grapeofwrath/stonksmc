---
title: "Mob stacking"
---
Alike mobs near each other merge into one mob with a label, like **x12 Zombie**. The stack keeps its size through restarts.

## Checking a stack

Middle-click a mob while holding any hoe to see its stack in chat: its size, the most it can hold, its spawn reason, whether its AI is on, and any breeding cooldown.

## What merges

Mobs of the same type, close together, with the same traits:

- baby or adult, and breeding cooldown
- sheep colour, and sheared or not
- villager profession, type and level
- slime and magma cube size
- variant (cat, horse, frog, wolf and so on)
- held items and armor
- spawn reason (spawner mobs only stack with spawner mobs)

Tamed, leashed, ridden and player-named mobs never stack. Bosses, villagers and golems don't stack by default.

## Killing a stack

Most deaths kill one mob, and the rest of the stack carries on at full health. Some kill the whole stack: falls, lava, fire, the void, drowning, suffocation and explosions.

**Sweeping Edge** kills one more mob per level when a player swings it.

When more than one mob dies, drops and XP are given for each.

## Shearing and feeding

**Shears** shear the whole stack, with wool for each sheep. Each sheep uses one durability; if the shears run out first, only that many are sheared.

**Breeding food** feeds the whole stack, one item per mob, as far as the food in your hand goes:

- Adults breed in pairs. 6 wheat on a stack of 10 cows breeds 6 of them, and a stack of 3 calves appears.
- Babies grow up a little, as when fed one at a time.

Bred animals stay apart from the rest until their breeding cooldown ends, and animals in love never stack, so two fed by hand find each other. Horses, wolves, cats and other tameable mobs, and turtles, frogs, sniffers, pandas and axolotls, are fed one at a time.

## Eggs

A stack of chickens lays for the whole stack: each time it lays, one egg per chicken, but no more than half the stack, rounded up. A stack of 10 lays 5 eggs, a stack of 7 lays 4. `lay-whole-stack: false` makes a stack lay like one chicken.

## Other items

A name tag, dye, a lead, a bucket, a saddle, or a golden apple on a zombie villager only affect one mob. That mob leaves the stack first. Dispensers shear one mob at a time.

## Transforming

A stack that turns into another mob (a zombie drowning, a pig struck by lightning) stays a stack.

## Spawners

Servers can turn off AI on spawner stacks. Idle stacks don't move or attack, and are labelled **(idle)**.

Spawners themselves can stack too: see [Spawner stacking](spawner-stacking.md).
