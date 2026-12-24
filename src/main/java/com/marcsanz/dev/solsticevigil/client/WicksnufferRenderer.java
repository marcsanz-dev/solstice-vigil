package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.Balance;
import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.entity.Wicksnuffer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public class WicksnufferRenderer extends MobRenderer<Wicksnuffer, WicksnufferRenderState, WicksnufferModel> {
    private static final Identifier TEXTURE = SolsticeVigil.id("textures/entity/wicksnuffer.png");

    public WicksnufferRenderer(EntityRendererProvider.Context context) {
        super(context, new WicksnufferModel(context.bakeLayer(WicksnufferModel.LAYER)), 0.3F);
    }

    @Override
    public WicksnufferRenderState createRenderState() {
        return new WicksnufferRenderState();
    }

    @Override
    public void extractRenderState(Wicksnuffer entity, WicksnufferRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.action = entity.state();
        state.dissolve = entity.dissolveAge == 0 ? 0 : Math.clamp((entity.dissolveAge + partialTicks) / Balance.DISSOLVE_TICKS, 0, 1);
    }

    @Override
    protected void scale(WicksnufferRenderState state, PoseStack pose) {
        float width = 1 - 0.7F * state.dissolve;
        pose.scale(width, 1 - 0.95F * state.dissolve, width);
    }

    @Override
    public Identifier getTextureLocation(WicksnufferRenderState state) {
        return TEXTURE;
    }
}
