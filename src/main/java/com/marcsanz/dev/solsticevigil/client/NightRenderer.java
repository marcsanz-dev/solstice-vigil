package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.SolsticeVigil;
import com.marcsanz.dev.solsticevigil.entity.NightCreature;
import com.marcsanz.dev.solsticevigil.entity.OldMotherRime;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

/** Dibuja cualquier criatura de la noche: solo cambian el modelo, la textura y el tamaño. */
public class NightRenderer<T extends NightCreature> extends MobRenderer<T, NightRenderState, EntityModel<NightRenderState>> {
    private final Identifier texture;
    private final float size;

    public NightRenderer(EntityRendererProvider.Context context, EntityModel<NightRenderState> model, float shadow, String name, float size) {
        super(context, model, shadow);
        this.texture = SolsticeVigil.id("textures/entity/" + name + ".png");
        this.size = size;
    }

    @Override
    public NightRenderState createRenderState() {
        return new NightRenderState();
    }

    @Override
    public void extractRenderState(T entity, NightRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.action = entity.action();
        state.dissolve = entity.dissolveAge == 0 ? 0 : Math.clamp((entity.dissolveAge + partialTicks) / entity.dissolveTicks(), 0, 1);
        state.blizzard = entity instanceof OldMotherRime rime && rime.isBlizzard();
    }

    @Override
    protected void scale(NightRenderState state, PoseStack pose) {
        float width = size * (1 - 0.7F * state.dissolve);
        pose.scale(width, size * (1 - 0.95F * state.dissolve), width);
    }

    @Override
    protected int getModelTint(NightRenderState state) {
        return state.blizzard ? 0x50E0F4FF : -1;
    }

    @Override
    public Identifier getTextureLocation(NightRenderState state) {
        return texture;
    }
}
