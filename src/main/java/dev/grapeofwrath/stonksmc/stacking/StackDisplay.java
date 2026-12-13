package dev.grapeofwrath.stonksmc.stacking;

import dev.grapeofwrath.stonksmc.compat.LevelledMobsCompat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.List;

/// The label above a stack: the mob's own name (name mode), or a text display riding it (text-display mode,
/// which leaves the name free for LevelledMobs' nametag).
final class StackDisplay {
    /// On a mob whose name this plugin set, so it's never mistaken for a name tag.
    static final NamespacedKey NAMED = new NamespacedKey("stonksmc", "named");
    /// On a mob whose AI this plugin turned off.
    static final NamespacedKey IDLE = new NamespacedKey("stonksmc", "idle");
    /// On text displays that are stack labels.
    static final NamespacedKey LABEL = new NamespacedKey("stonksmc", "label");

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final MobStacking stacking;

    StackDisplay(MobStacking stacking) {
        this.stacking = stacking;
    }

    static boolean isLabel(Entity e) {
        return e instanceof TextDisplay && e.getPersistentDataContainer().has(LABEL);
    }

    boolean namedByUs(Mob mob) {
        return mob.getPersistentDataContainer().has(NAMED);
    }

    MobSettings.DisplayMode mode(MobSettings s) {
        var mode = s.display().mode();
        if (mode != MobSettings.DisplayMode.AUTO) return mode;
        return stacking.levelledSupport() ? MobSettings.DisplayMode.TEXT_DISPLAY : MobSettings.DisplayMode.NAME;
    }

    void update(Mob mob, MobSettings s, int size, boolean idle) {
        var d = s.display();
        if (size <= 1 && d.hideAtOne()) {
            clear(mob);
            return;
        }
        Component text = render(mob, s, size, idle);
        if (mode(s) == MobSettings.DisplayMode.TEXT_DISPLAY) {
            clearName(mob);
            TextDisplay label = label(mob);
            if (label == null) label = spawnLabel(mob);
            if (label == null) return;
            label.text(text);
            label.setTransformation(offset(d.offset()));
        } else {
            removeLabels(mob);
            mob.customName(text);
            mob.setCustomNameVisible(d.alwaysVisible());
            mob.getPersistentDataContainer().set(NAMED, PersistentDataType.BOOLEAN, true);
        }
    }

    Component render(Mob mob, MobSettings s, int size, boolean idle) {
        var max = mob.getAttribute(Attribute.MAX_HEALTH);
        Integer level = stacking.levelledSupport() ? LevelledMobsCompat.level(mob) : null;
        double hp = mob.getHealth();
        TagResolver tags = TagResolver.resolver(
                Placeholder.unparsed("size", Integer.toString(size)),
                Placeholder.unparsed("max", Integer.toString(s.maxSize())),
                Placeholder.component("type", Component.translatable(mob.getType())),
                Placeholder.unparsed("health", fmt(hp)),
                Placeholder.unparsed("health_rounded", Long.toString((long) Math.ceil(hp))),
                Placeholder.styling("health_color", healthColor(s.levelled(), hp)),
                Placeholder.unparsed("max_health", fmt(max != null ? max.getValue() : hp)),
                Placeholder.unparsed("level", level == null ? "" : level.toString()),
                Placeholder.component("ai", idle ? MM.deserialize(s.display().aiTag()) : Component.empty()));
        Component text = MM.deserialize(s.display().format(), tags);
        if (showsHealth(mob, s)) text = text.append(MM.deserialize(s.levelled().healthFormat(), tags));
        return text;
    }

    /// Whether the label carries LevelledMobs-style health: a levelled stack of a kind `show-health` covers.
    /// The health is the stack's living mob's, the one a single kill takes first.
    boolean showsHealth(Mob mob, MobSettings s) {
        if (!stacking.levelledSupport() || LevelledMobsCompat.level(mob) == null) return false;
        return switch (s.levelled().showHealth()) {
            case ALL -> true;
            case HOSTILE -> mob instanceof Enemy;
            case NONE -> false;
        };
    }

    /// The colour of LevelledMobs' `%health-indicator-color%`: one tier per `health-tier-size` of health.
    static TextColor healthColor(MobSettings.Levelled l, double hp) {
        int tier = (int) Math.ceil(hp / l.healthTierSize()) - 1;
        var colors = l.healthColors();
        return colors.get(Math.clamp(tier, 0, colors.size() - 1));
    }

    private static String fmt(double hp) {
        return hp == Math.rint(hp) ? Integer.toString((int) hp) : String.format("%.1f", hp);
    }

    /// Whether a stack that should have a text-display label has lost it (labels aren't saved with the world).
    boolean missing(Mob mob, MobSettings s) {
        return mode(s) == MobSettings.DisplayMode.TEXT_DISPLAY && label(mob) == null;
    }

    /// Takes the label off a mob (its name, if this plugin set it, and any text display).
    void clear(Mob mob) {
        clearName(mob);
        removeLabels(mob);
    }

    private void clearName(Mob mob) {
        if (namedByUs(mob)) {
            mob.customName(null);
            mob.setCustomNameVisible(false);
            mob.getPersistentDataContainer().remove(NAMED);
        }
    }

    private static void removeLabels(Mob mob) {
        for (Entity p : List.copyOf(mob.getPassengers())) {
            if (isLabel(p)) p.remove();
        }
    }

    /// Clears label state copied onto a fresh copy of a stack; its label is rebuilt when its size is set.
    void stripLabelData(Mob copy) {
        removeLabels(copy);
        clearName(copy);
    }

    private static TextDisplay label(Mob mob) {
        for (Entity p : mob.getPassengers()) {
            if (isLabel(p)) return (TextDisplay) p;
        }
        return null;
    }

    private TextDisplay spawnLabel(Mob mob) {
        TextDisplay label = mob.getWorld().spawn(mob.getLocation(), TextDisplay.class, t -> {
            t.setPersistent(false);
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(64, 0, 0, 0));
            t.setShadowed(true);
            t.getPersistentDataContainer().set(LABEL, PersistentDataType.BOOLEAN, true);
        });
        if (!mob.addPassenger(label)) {
            label.remove();
            return null;
        }
        return label;
    }

    private static Transformation offset(double y) {
        return new Transformation(new Vector3f(0, (float) y, 0), new AxisAngle4f(), new Vector3f(1, 1, 1), new AxisAngle4f());
    }

    /// Removes labels left riding nothing (their mob died or was removed).
    void removeOrphanLabels() {
        for (World w : Bukkit.getWorlds()) {
            for (TextDisplay t : w.getEntitiesByClass(TextDisplay.class)) {
                if (isLabel(t) && !t.isInsideVehicle()) t.remove();
            }
        }
    }
}
