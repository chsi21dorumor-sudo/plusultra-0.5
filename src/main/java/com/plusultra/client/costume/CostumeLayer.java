package com.plusultra.client.costume;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.plusultra.costume.CostumeItem;
import com.plusultra.costume.Costumes;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** Draws the 3D costume for whatever costume pieces the entity is wearing. Works for any humanoid model. */
public class CostumeLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {

    public CostumeLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, T entity, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        for (EquipmentSlot slot : Costumes.SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!(stack.getItem() instanceof CostumeItem item) || item.getEquipmentSlot() != slot) continue;
            GeoCostume geo = CostumeCache.get(CostumeItem.setOf(stack));
            if (geo == null) continue;
            VertexConsumer vc = buffer.getBuffer(RenderType.armorCutoutNoCull(geo.texture()));
            int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0.0F);
            geo.render(slot, getParentModel(), poseStack, vc, packedLight, overlay);
        }
    }
}
