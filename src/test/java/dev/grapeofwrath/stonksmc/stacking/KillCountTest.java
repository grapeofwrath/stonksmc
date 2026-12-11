package dev.grapeofwrath.stonksmc.stacking;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class KillCountTest {
    private static final String SWEEP = "minecraft:sweeping_edge";

    private static KillCount.Rules rules(int maxPerHit, boolean playerOnly) {
        return new KillCount.Rules(new KillCount.One(),
                Map.of("FALL", new KillCount.All(), "FIRE_TICK", new KillCount.Count(5)),
                Map.of(SWEEP, new KillCount.EnchantRule(1, Set.of("ENTITY_ATTACK", "ENTITY_SWEEP_ATTACK"))),
                maxPerHit, playerOnly);
    }

    @Test
    void defaultKillsOne() {
        assertEquals(1, KillCount.resolve(rules(0, true), 20, "KILL", Map.of(), false));
    }

    @Test
    void causeRules() {
        assertEquals(20, KillCount.resolve(rules(0, true), 20, "FALL", Map.of(), false));
        assertEquals(5, KillCount.resolve(rules(0, true), 20, "FIRE_TICK", Map.of(), false));
        assertEquals(3, KillCount.resolve(rules(0, true), 3, "FIRE_TICK", Map.of(), false));
    }

    @Test
    void enchantmentsAddPerLevel() {
        assertEquals(4, KillCount.resolve(rules(0, true), 20, "ENTITY_ATTACK", Map.of(SWEEP, 3), true));
        assertEquals(1, KillCount.resolve(rules(0, true), 20, "PROJECTILE", Map.of(SWEEP, 3), true));
        assertEquals(1, KillCount.resolve(rules(0, true), 20, "ENTITY_ATTACK", Map.of("minecraft:sharpness", 5), true));
    }

    @Test
    void enchantmentsPlayerOnly() {
        assertEquals(1, KillCount.resolve(rules(0, true), 20, "ENTITY_ATTACK", Map.of(SWEEP, 3), false));
        assertEquals(4, KillCount.resolve(rules(0, false), 20, "ENTITY_ATTACK", Map.of(SWEEP, 3), false));
    }

    @Test
    void capAndClamp() {
        assertEquals(10, KillCount.resolve(rules(10, true), 50, "FALL", Map.of(), false));
        assertEquals(2, KillCount.resolve(rules(0, true), 2, "ENTITY_ATTACK", Map.of(SWEEP, 3), true));
        assertEquals(1, KillCount.resolve(rules(0, true), 1, "FALL", Map.of(), false));
    }

    @Test
    void parseRules() {
        assertInstanceOf(KillCount.One.class, KillCount.Rule.parse("one"));
        assertInstanceOf(KillCount.All.class, KillCount.Rule.parse("ALL"));
        assertEquals(new KillCount.Count(7), KillCount.Rule.parse(7));
        assertEquals(new KillCount.Count(3), KillCount.Rule.parse("3"));
        assertNull(KillCount.Rule.parse("0"));
        assertNull(KillCount.Rule.parse("lots"));
    }
}
