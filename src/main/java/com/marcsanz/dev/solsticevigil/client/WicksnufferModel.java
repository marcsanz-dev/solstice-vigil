package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/** Pequeño, encorvado y con los carrillos hinchados. Textura de 64x32. */
public class WicksnufferModel extends EntityModel<WicksnufferRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(SolsticeVigil.id("wicksnuffer"), "main");

    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart leftCheek;
    private final ModelPart rightCheek;
    private final ModelPart leftArm;
    private final ModelPart rightArm;
    private final ModelPart leftLeg;
    private final ModelPart rightLeg;

    public WicksnufferModel(ModelPart root) {
        super(root);
        body = root.getChild("body");
        head = body.getChild("head");
        leftCheek = head.getChild("left_cheek");
        rightCheek = head.getChild("right_cheek");
        leftArm = body.getChild("left_arm");
        rightArm = body.getChild("right_arm");
        leftLeg = root.getChild("left_leg");
        rightLeg = root.getChild("right_leg");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // El cuerpo gira desde la cadera; así se encorva hacia delante.
        PartDefinition body = root.addOrReplaceChild("body",
            CubeListBuilder.create().texOffs(0, 14).addBox(-2.5F, -8, -1.5F, 5, 8, 3), PartPose.offset(0, 18, 0));
        PartDefinition head = body.addOrReplaceChild("head",
            CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.5F, -6, -4.5F, 7, 6, 7)
                .texOffs(28, 0).addBox(-2.5F, -9, -2.5F, 5, 3, 4)
                .texOffs(46, 0).addBox(-1, -12, -0.5F, 2, 3, 2),
            PartPose.offset(0, -8, -0.5F));
        head.addOrReplaceChild("left_cheek", CubeListBuilder.create().texOffs(28, 8).addBox(-1.5F, -1.5F, -1.5F, 3, 3, 3), PartPose.offset(2.6F, -2, -4));
        head.addOrReplaceChild("right_cheek", CubeListBuilder.create().texOffs(28, 8).mirror().addBox(-1.5F, -1.5F, -1.5F, 3, 3, 3), PartPose.offset(-2.6F, -2, -4));
        body.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(18, 14).addBox(0, 0, -1, 2, 9, 2), PartPose.offset(2.5F, -7.5F, 0));
        body.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(18, 14).mirror().addBox(-2, 0, -1, 2, 9, 2), PartPose.offset(-2.5F, -7.5F, 0));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(28, 16).addBox(-1, 0, -1, 2, 6, 2), PartPose.offset(1.4F, 18, 0));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(28, 16).mirror().addBox(-1, 0, -1, 2, 6, 2), PartPose.offset(-1.4F, 18, 0));
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override
    public void setupAnim(WicksnufferRenderState state) {
        super.setupAnim(state);
        float walk = state.walkAnimationPos * 0.9F;
        float stride = state.walkAnimationSpeed;
        float breath = Mth.sin(state.ageInTicks * 0.12F);

        body.xRot = 0.45F;
        head.xRot = -0.45F + state.xRot * Mth.DEG_TO_RAD;
        head.yRot = state.yRot * Mth.DEG_TO_RAD;
        leftLeg.xRot = Mth.cos(walk) * 1.2F * stride;
        rightLeg.xRot = -leftLeg.xRot;
        leftArm.xRot = -0.35F - Mth.cos(walk) * 0.7F * stride + breath * 0.05F;
        rightArm.xRot = -0.35F + Mth.cos(walk) * 0.7F * stride - breath * 0.05F;
        float cheeks = 1.0F + breath * 0.05F;

        switch (state.action) {
            case INHALE -> {
                body.xRot = -0.15F;
                head.xRot = -0.35F;
                cheeks = 1.75F + Mth.sin(state.ageInTicks * 1.5F) * 0.08F;
                leftArm.xRot = rightArm.xRot = 0.5F;
                leftArm.zRot = -0.6F;
                rightArm.zRot = 0.6F;
            }
            case BLOW -> {
                body.xRot = 0.7F;
                head.xRot = -0.6F;
                cheeks = 1.35F + Mth.sin(state.ageInTicks * 2.2F) * 0.12F;
                leftArm.xRot = rightArm.xRot = -1.3F;
                leftArm.zRot = 0.35F;
                rightArm.zRot = -0.35F;
            }
            case FLEE -> {
                leftArm.xRot = rightArm.xRot = -2.7F;
                leftArm.zRot = Mth.sin(state.ageInTicks * 0.9F) * 0.3F;
                rightArm.zRot = -leftArm.zRot;
            }
            case DEFEND -> leftArm.xRot = rightArm.xRot = -1.4F + Mth.sin(state.ageInTicks * 0.6F) * 0.4F;
            default -> {}
        }
        scaleCheek(leftCheek, cheeks);
        scaleCheek(rightCheek, cheeks);
    }

    private static void scaleCheek(ModelPart cheek, float scale) {
        cheek.xScale = cheek.yScale = cheek.zScale = scale;
    }
}
