package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.entity.Cinderthief;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** Diablillo flaco de orejas largas, con un saco a la espalda. Textura de 64x32. */
public class CinderthiefModel extends EntityModel<NightRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(SolsticeVigil.id("cinderthief"), "main");

    private final ModelPart body, head, leftArm, rightArm, leftLeg, rightLeg, leftEar, rightEar, ember;

    public CinderthiefModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        leftEar = head.getChild("left_ear");
        rightEar = head.getChild("right_ear");
        leftArm = body.getChild("left_arm");
        rightArm = body.getChild("right_arm");
        ember = body.getChild("ember");
        leftLeg = root.getChild("left_leg");
        rightLeg = root.getChild("right_leg");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 12).addBox(-2, -6, -1.5F, 4, 6, 3)
            .texOffs(28, 12).addBox(-2.5F, -6.5F, 1.5F, 5, 6, 3), PartPose.offset(0, 19, 0));
        PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-3, -5, -3, 6, 5, 5)
            .texOffs(24, 4).addBox(-0.5F, -2.5F, -5, 1, 1, 2), PartPose.offset(0, -6, -0.5F));
        head.addOrReplaceChild("left_ear", CubeListBuilder.create().texOffs(24, 0).addBox(0, -1, -0.5F, 5, 2, 1), PartPose.offset(3, -3, 0));
        head.addOrReplaceChild("right_ear", CubeListBuilder.create().texOffs(24, 0).mirror().addBox(-5, -1, -0.5F, 5, 2, 1), PartPose.offset(-3, -3, 0));
        body.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(16, 12).addBox(0, 0, -0.5F, 1, 7, 1), PartPose.offset(2, -5.5F, 0));
        body.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(16, 12).mirror().addBox(-1, 0, -0.5F, 1, 7, 1), PartPose.offset(-2, -5.5F, 0));
        body.addOrReplaceChild("ember", CubeListBuilder.create().texOffs(40, 0).addBox(-1.5F, -1.5F, -1.5F, 3, 3, 3), PartPose.offset(0, -4, -6.5F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(22, 12).addBox(-0.5F, 0, -0.5F, 1, 5, 1), PartPose.offset(1.2F, 19, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(22, 12).mirror().addBox(-0.5F, 0, -0.5F, 1, 5, 1), PartPose.offset(-1.2F, 19, 0));
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public void setupAnim(NightRenderState state) {
        super.setupAnim(state);
        float walk = state.walkAnimationPos * 1.1F, stride = Math.min(1, state.walkAnimationSpeed);
        boolean running = state.action == Cinderthief.CHASE || state.action == Cinderthief.ESCAPE;
        body.xRot = running || state.action == Cinderthief.DODGE ? 0.4F : 0.2F;
        head.xRot = -body.xRot + state.xRot * Mth.DEG_TO_RAD;
        head.yRot = state.yRot * Mth.DEG_TO_RAD;
        leftLeg.xRot = Mth.cos(walk) * 1.4F * stride;
        rightLeg.xRot = -leftLeg.xRot;
        leftArm.xRot = -0.3F - Mth.cos(walk) * stride;
        rightArm.xRot = -0.3F + Mth.cos(walk) * stride;
        leftEar.zRot = -0.35F + Mth.sin(state.ageInTicks * 0.2F) * 0.08F;
        ember.visible = state.action == Cinderthief.ESCAPE;
        if (state.action == Cinderthief.SCREECH) {
            body.xRot = -0.2F;
            head.xRot = -0.3F;
            head.zRot = Mth.sin(state.ageInTicks * 2.5F) * 0.12F;
            leftArm.xRot = rightArm.xRot = -2.6F;
            leftArm.zRot = 0.4F;
            rightArm.zRot = -0.4F;
            leftEar.zRot = -0.9F;
        } else if (running) {
            // Brazos al frente: para agarrar la Brasa o para llevarla.
            leftArm.xRot = rightArm.xRot = -1.7F;
            leftArm.yRot = 0.25F;
            rightArm.yRot = -0.25F;
            ember.yRot = state.ageInTicks * 0.2F;
        }
        rightEar.zRot = -leftEar.zRot;
    }
}
