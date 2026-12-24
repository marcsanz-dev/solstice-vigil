package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.entity.OldMotherRime;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

/** Anciana altísima con vestido de escarcha, melena blanca y corona de carámbanos. Textura de 128x128. */
public class OldMotherRimeModel extends EntityModel<NightRenderState> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(SolsticeVigil.id("old_mother_rime"), "main");

    private final ModelPart skirt, torso, head, hair, leftArm, rightArm;

    public OldMotherRimeModel(ModelPart root) {
        // Translúcido para verse a medias cuando atraviesa algo convertida en ventisca.
        super(root, RenderTypes::entityTranslucent);
        skirt = root.getChild("skirt");
        torso = root.getChild("torso");
        head = torso.getChild("head");
        hair = head.getChild("hair");
        leftArm = torso.getChild("left_arm");
        rightArm = torso.getChild("right_arm");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("skirt", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-10, 0, -7, 20, 13, 14)
            .texOffs(0, 28).addBox(-7, -12, -5, 14, 12, 10), PartPose.offset(0, 11, 0));
        PartDefinition torso = root.addOrReplaceChild("torso", CubeListBuilder.create()
            .texOffs(50, 28).addBox(-5, -12, -3, 10, 12, 6)
            .texOffs(52, 50).addBox(-7, -13, -4, 14, 5, 8), PartPose.offset(0, -1, 0));
        CubeListBuilder skull = CubeListBuilder.create().texOffs(84, 28).addBox(-4, -9, -4, 8, 9, 8);
        int[][] spikes = {{-5, 6}, {-3, 8}, {-1, 11}, {1, 8}, {3, 6}};
        for (int[] spike : spikes) {
            skull.texOffs(28, 50).addBox(spike[0], -8 - spike[1], -4.5F, 2, spike[1], 2);
        }
        PartDefinition head = torso.addOrReplaceChild("head", skull, PartPose.offset(0, -13, -0.5F));
        head.addOrReplaceChild("hair", CubeListBuilder.create().texOffs(0, 50).addBox(-5, 0, 0, 10, 18, 3), PartPose.offset(0, -9, 2.5F));
        torso.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(38, 50).addBox(0, -1, -1.5F, 3, 20, 3), PartPose.offset(5.5F, -10.5F, 0));
        torso.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(38, 50).mirror().addBox(-3, -1, -1.5F, 3, 20, 3), PartPose.offset(-5.5F, -10.5F, 0));
        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(NightRenderState state) {
        super.setupAnim(state);
        float sway = Mth.sin(state.ageInTicks * 0.07F);
        skirt.zRot = sway * 0.03F;
        torso.xRot = 0.15F;
        torso.zRot = -sway * 0.04F;
        head.xRot = -0.05F;
        hair.xRot = 0.12F + sway * 0.05F;
        leftArm.xRot = -0.35F + sway * 0.08F;
        rightArm.xRot = -0.35F - sway * 0.08F;
        leftArm.zRot = -0.12F;
        rightArm.zRot = 0.12F;
        switch (state.action) {
            case OldMotherRime.EXHALE -> {
                torso.xRot = 0.35F;
                head.xRot = -0.4F;
                leftArm.xRot = rightArm.xRot = 0.6F;
                leftArm.zRot = -0.7F;
                rightArm.zRot = 0.7F;
            }
            case OldMotherRime.STUNNED -> {
                // Se cubre la cara: la Brasa la ha quemado.
                torso.xRot = -0.2F + Mth.sin(state.ageInTicks) * 0.03F;
                head.xRot = 0.35F;
                leftArm.xRot = rightArm.xRot = -2.2F;
                leftArm.zRot = 0.35F;
                rightArm.zRot = -0.35F;
            }
            case OldMotherRime.SNUFF -> {
                torso.xRot = 0.5F;
                leftArm.xRot = rightArm.xRot = -1.6F + sway * 0.1F;
            }
            case OldMotherRime.BOW -> {
                torso.xRot = 0.9F;
                head.xRot = 0.4F;
                rightArm.xRot = -0.9F;
            }
            case OldMotherRime.DISSOLVING -> {
                // Se derrite: mira al cielo con los brazos en alto, temblando.
                torso.xRot = -0.25F;
                torso.zRot = Mth.sin(state.ageInTicks * 1.7F) * 0.06F;
                head.xRot = -0.6F;
                leftArm.xRot = rightArm.xRot = -2.7F + Mth.sin(state.ageInTicks * 1.3F) * 0.1F;
                leftArm.zRot = -0.5F;
                rightArm.zRot = 0.5F;
            }
            default -> {}
        }
    }
}
