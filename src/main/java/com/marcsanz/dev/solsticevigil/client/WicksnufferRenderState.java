package com.marcsanz.dev.solsticevigil.client;

import com.marcsanz.dev.solsticevigil.entity.Wicksnuffer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class WicksnufferRenderState extends LivingEntityRenderState {
    public Wicksnuffer.State action = Wicksnuffer.State.ADVANCE;
    /** De 0 (entero) a 1 (deshecho). */
    public float dissolve;
}
