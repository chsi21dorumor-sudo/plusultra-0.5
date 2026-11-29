package com.plusultra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.plusultra.PlusUltra;
import com.plusultra.client.costume.CostumeLayer;
import com.plusultra.entity.HeroEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Pro heroes use the player model with their HD skin, plus the 3D costume layer. */
public class HeroRenderer extends HumanoidMobRenderer<HeroEntity, PlayerModel<HeroEntity>> {
    private final ResourceLocation texture;
    private final float scale;

    public HeroRenderer(EntityRendererProvider.Context context, HeroEntity.Kind kind) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f * kind.scale);
        this.texture = PlusUltra.id("textures/entity/" + kind.texture + ".png");
        this.scale = kind.scale;
        this.addLayer(new CostumeLayer<>(this));
    }

    @Override
    protected void scale(HeroEntity entity, PoseStack poseStack, float partialTickTime) {
        poseStack.scale(scale, scale, scale);
    }

    @Override
    public ResourceLocation getTextureLocation(HeroEntity entity) {
        return texture;
    }
}
