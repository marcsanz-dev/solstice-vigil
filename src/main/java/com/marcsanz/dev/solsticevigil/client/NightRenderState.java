package com.marcsanz.dev.solsticevigil.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class NightRenderState extends LivingEntityRenderState {
    public int action;
    /** De 0 (entera) a 1 (deshecha). */
    public float dissolve;
    public boolean blizzard;
}
