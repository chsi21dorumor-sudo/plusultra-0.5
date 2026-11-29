package com.plusultra.costume;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * One of four generic costume pieces. Which of the 76 costumes it shows is stored in the item's custom data
 * under "costume", so a single item type can be any set.
 */
public class CostumeItem extends ArmorItem {
    public static final String KEY = "costume";

    public CostumeItem(Holder<ArmorMaterial> material, Type type, Item.Properties properties) {
        super(material, type, properties);
    }

    /** The set id stored on the stack, or "" if none. */
    public static String setOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getString(KEY);
    }

    public static void setSet(ItemStack stack, String setId) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(KEY, setId));
        CostumeSets.Info info = CostumeSets.all().get(setId);
        if (info != null && stack.getItem() instanceof CostumeItem item) {
            stack.set(DataComponents.CUSTOM_NAME,
                    Component.literal(info.name() + " - " + pieceName(item.getEquipmentSlot()))
                            .withStyle(style -> style.withItalic(false)));
        }
    }

    public static ItemStack make(Item item, String setId) {
        ItemStack stack = new ItemStack(item);
        setSet(stack, setId);
        return stack;
    }

    public static String pieceName(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> "Mask";
            case CHEST -> "Chestplate";
            case LEGS -> "Leggings";
            default -> "Boots";
        };
    }
}
