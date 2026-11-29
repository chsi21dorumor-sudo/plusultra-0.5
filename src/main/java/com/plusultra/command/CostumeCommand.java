package com.plusultra.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.plusultra.costume.CostumeItem;
import com.plusultra.costume.CostumeSets;
import com.plusultra.costume.Costumes;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** /costume list | give <set> | set <set>. */
public final class CostumeCommand {
    private CostumeCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("costume")
                .then(Commands.literal("list").executes(c -> list(c)))
                .then(Commands.literal("give").then(Commands.argument("set", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(CostumeSets.all().keySet(), b))
                        .executes(c -> give(c))))
                .then(Commands.literal("set").then(Commands.argument("set", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(CostumeSets.all().keySet(), b))
                        .executes(c -> set(c)))));
    }

    private static int fail(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendFailure(Component.literal(msg));
        return 0;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        c.getSource().sendSuccess(() -> Component.literal(CostumeSets.all().size() + " costumes: "
                + String.join(", ", CostumeSets.all().keySet())), false);
        return CostumeSets.all().size();
    }

    /** Gives every piece the set has. */
    private static int give(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(c, "set");
        CostumeSets.Info info = CostumeSets.all().get(id);
        if (info == null) return fail(c, "Unknown costume: " + id + " (use /costume list)");
        int n = 0;
        for (EquipmentSlot slot : Costumes.SLOTS) {
            if (!info.has(slot)) continue;
            ItemStack stack = CostumeItem.make(Costumes.itemFor(slot), id);
            if (!p.getInventory().add(stack)) p.drop(stack, false);
            n++;
        }
        int count = n;
        c.getSource().sendSuccess(() -> Component.literal("Gave " + count + " pieces of " + info.name()), false);
        return n;
    }

    /** Changes every costume piece the player is wearing or holding to another set. */
    private static int set(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        String id = StringArgumentType.getString(c, "set");
        if (!CostumeSets.all().containsKey(id)) return fail(c, "Unknown costume: " + id + " (use /costume list)");
        int n = 0;
        for (EquipmentSlot slot : Costumes.SLOTS) {
            ItemStack stack = p.getItemBySlot(slot);
            if (stack.getItem() instanceof CostumeItem) {
                CostumeItem.setSet(stack, id);
                n++;
            }
        }
        ItemStack held = p.getMainHandItem();
        if (held.getItem() instanceof CostumeItem) {
            CostumeItem.setSet(held, id);
            n++;
        }
        if (n == 0) return fail(c, "Wear or hold a costume piece first (creative tab: Plus Ultra Costumes).");
        int count = n;
        c.getSource().sendSuccess(() -> Component.literal("Changed " + count + " piece(s) to " + id), false);
        return n;
    }
}
