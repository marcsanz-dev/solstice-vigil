package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.entity.Rimehauler;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** Ancho y encorvado bajo el bloque de hielo que lleva a la espalda. Textura de 128x64. */
public class RimehaulerModel extends EntityModel<NightRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(SolsticeVigil.id("rimehauler"), "main");

    private final ModelPart body, head, leftArm, rightArm, leftLeg, rightLeg;

    public RimehaulerModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        leftArm = body.getChild("left_arm");
        rightArm = body.getChild("right_arm");
        leftLeg = root.getChild("left_leg");
        rightLeg = root.getChild("right_leg");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-7, -13, -4.5F, 14, 13, 9)
            .texOffs(48, 16).addBox(-7, -18, 4.5F, 14, 12, 8), PartPose.offset(0, 17, 0));
        body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(48, 0).addBox(-4, -4, -7, 8, 7, 7), PartPose.offset(0, -10, -3.5F));
        body.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(0, 24).addBox(0, -2, -2.5F, 5, 16, 5), PartPose.offset(6.5F, -10, 0));
        body.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(0, 24).mirror().addBox(-5, -2, -2.5F, 5, 16, 5), PartPose.offset(-6.5F, -10, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(22, 24).addBox(-2.5F, 0, -2.5F, 5, 8, 5), PartPose.offset(3.8F, 16, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(22, 24).mirror().addBox(-2.5F, 0, -2.5F, 5, 8, 5), PartPose.offset(-3.8F, 16, 0));
        return LayerDefinition.create(mesh, 128, 64);
    }

    @Override
    public void setupAnim(NightRenderState state) {
        super.setupAnim(state);
        float walk = state.walkAnimationPos * 0.8F, stride = Math.min(1, state.walkAnimationSpeed * 1.5F);
        body.xRot = 0.35F;
        body.zRot = Mth.cos(walk) * 0.08F * stride;
        head.xRot = -0.35F + state.xRot * Mth.DEG_TO_RAD;
        head.yRot = state.yRot * Mth.DEG_TO_RAD * 0.6F;
        leftLeg.xRot = Mth.cos(walk) * 0.8F * stride;
        rightLeg.xRot = -leftLeg.xRot;
        leftArm.xRot = -0.35F - Mth.cos(walk) * 0.6F * stride;
        rightArm.xRot = -0.35F + Mth.cos(walk) * 0.6F * stride;
        switch (state.action) {
            case Rimehauler.PREPARE -> {
                // Alza los brazos hacia el hielo de la espalda, temblando por el esfuerzo.
                body.xRot = -0.15F + Mth.sin(state.ageInTicks * 1.5F) * 0.03F;
                head.xRot = 0.2F;
                leftArm.xRot = rightArm.xRot = -3.0F;
            }
            case Rimehauler.FLEE -> leftArm.xRot = rightArm.xRot = -2.2F;
            case Rimehauler.DEFEND -> leftArm.xRot = rightArm.xRot = -1.5F + Mth.sin(state.ageInTicks * 0.4F) * 0.5F;
            default -> {}
        }
    }
}
