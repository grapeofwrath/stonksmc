package dev.grapeofwrath.stonksmc;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.grapeofwrath.stonksmc.stacking.MobStacking;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;

import java.util.List;

/// Registers `/stonks` before the server starts.
public final class StonksMCBootstrap implements PluginBootstrap {
    /// Most mobs `/stonks stack split` spawns in one go.
    private static final int SPLIT_LIMIT = 500;

    @Override
    public void bootstrap(BootstrapContext context) {
        context.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            var stack = Commands.literal("stack")
                    .then(Commands.literal("info")
                            .requires(s -> s.getSender().hasPermission("stonksmc.stack.info"))
                            .executes(StonksMCBootstrap::info))
                    .then(Commands.literal("merge")
                            .requires(s -> s.getSender().hasPermission("stonksmc.stack.admin"))
                            .executes(ctx -> merge(ctx, 10))
                            .then(Commands.argument("radius", DoubleArgumentType.doubleArg(1, 64))
                                    .executes(ctx -> merge(ctx, DoubleArgumentType.getDouble(ctx, "radius")))))
                    .then(Commands.literal("split")
                            .requires(s -> s.getSender().hasPermission("stonksmc.stack.admin"))
                            .executes(ctx -> split(ctx, 10))
                            .then(Commands.argument("radius", DoubleArgumentType.doubleArg(1, 64))
                                    .executes(ctx -> split(ctx, DoubleArgumentType.getDouble(ctx, "radius")))));
            event.registrar().register(Commands.literal("stonks")
                    .then(Commands.literal("reload")
                            .requires(s -> s.getSender().hasPermission("stonksmc.reload"))
                            .executes(ctx -> {
                                StonksMC.instance().reload();
                                ctx.getSource().getSender().sendMessage(Component.text("StonksMC reloaded", NamedTextColor.GREEN));
                                return Command.SINGLE_SUCCESS;
                            }))
                    .then(stack)
                    .build(), "StonksMC commands", List.of());
        });
    }

    private static int info(CommandContext<CommandSourceStack> ctx) {
        var sender = ctx.getSource().getSender();
        Entity looked = ctx.getSource().getExecutor() instanceof Player p ? p.getTargetEntity(16) : null;
        if (!(looked instanceof Mob mob)) {
            sender.sendMessage(Component.text("Look at a mob", NamedTextColor.RED));
            return 0;
        }
        var s = StonksMC.instance().stacking().settings(mob);
        sender.sendMessage(Component.text()
                .append(Component.translatable(mob.getType(), NamedTextColor.YELLOW))
                .append(Component.text(" x" + MobStacking.size(mob), NamedTextColor.WHITE))
                .append(Component.text(s == null ? " (doesn't stack here)" : " / max " + s.maxSize(), NamedTextColor.GRAY))
                .append(Component.text(" | spawn " + mob.getEntitySpawnReason()
                        + " | AI " + (mob.isAware() ? "on" : "off") + breeding(mob), NamedTextColor.GRAY)));
        return Command.SINGLE_SUCCESS;
    }

    /// Breeding state, which keeps animals out of other stacks: the cooldown left after breeding, or love mode.
    private static String breeding(Mob mob) {
        if (!(mob instanceof Animals a) || !a.isAdult()) return "";
        if (a.isLoveMode()) return " | in love";
        int seconds = (a.getAge() + 19) / 20;
        if (seconds <= 0) return "";
        return " | breeding cooldown " + (seconds >= 60 ? seconds / 60 + "m " : "") + seconds % 60 + "s";
    }

    private static int merge(CommandContext<CommandSourceStack> ctx, double radius) {
        var stacking = StonksMC.instance().stacking();
        var loc = ctx.getSource().getLocation();
        int merged = 0;
        for (Entity e : loc.getWorld().getNearbyEntities(loc, radius, radius, radius, e -> e instanceof Mob)) {
            if (e.isValid()) merged += stacking.mergeAround((Mob) e, radius);
        }
        ctx.getSource().getSender().sendMessage(Component.text("Merged " + merged + " mobs into stacks", NamedTextColor.GREEN));
        return merged;
    }

    private static int split(CommandContext<CommandSourceStack> ctx, double radius) {
        var stacking = StonksMC.instance().stacking();
        var loc = ctx.getSource().getLocation();
        int split = 0;
        for (Entity e : loc.getWorld().getNearbyEntities(loc, radius, radius, radius, e -> e instanceof Mob)) {
            if (split >= SPLIT_LIMIT) break;
            split += stacking.splitAll((Mob) e, SPLIT_LIMIT - split);
        }
        ctx.getSource().getSender().sendMessage(Component.text("Split off " + split + " mobs", NamedTextColor.GREEN));
        return split;
    }
}
