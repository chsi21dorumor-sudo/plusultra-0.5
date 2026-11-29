package com.plusultra.costume;

import com.plusultra.core.ModItems;
import com.plusultra.entity.VillainEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Helpers for dressing mobs in costumes. */
public final class Costumes {
    public static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private Costumes() {}

    public static Item itemFor(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> ModItems.COSTUME_MASK.get();
            case CHEST -> ModItems.COSTUME_CHEST.get();
            case LEGS -> ModItems.COSTUME_LEGGINGS.get();
            default -> ModItems.COSTUME_BOOTS.get();
        };
    }

    /** Puts every piece the set provides on the mob, and stops it from dropping them. */
    public static void equip(Mob mob, String setId) {
        CostumeSets.Info info = CostumeSets.all().get(setId);
        if (info == null) return;
        for (EquipmentSlot slot : SLOTS) {
            if (!info.has(slot)) continue;
            mob.setItemSlot(slot, CostumeItem.make(itemFor(slot), setId));
            mob.setDropChance(slot, 0.0f);
        }
    }

    public static boolean isDressed(Mob mob) {
        for (EquipmentSlot slot : SLOTS) {
            if (mob.getItemBySlot(slot).getItem() instanceof CostumeItem) return true;
        }
        return false;
    }

    public static String forVillain(VillainEntity.Kind kind) {
        return switch (kind) {
            case DECAY_LORD -> "shigaraki_ver1";
            case NOMU -> "muscular";
            case HERO_KILLER -> "kurogiri";
            case BLUE_FLAME -> "dabi";
            case THUG -> "compress";
            case ALL_FOR_ONE -> "allforone";
        };
    }
}
