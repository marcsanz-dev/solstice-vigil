package com.marcsanz.dev.solsticevigil.entity;

import com.marcsanz.dev.solsticevigil.vigil.LinkedBrazier;
import com.marcsanz.dev.solsticevigil.vigil.Vigil;
import net.minecraft.world.entity.Mob;
import org.jspecify.annotations.Nullable;

/** Criatura que pertenece a una Vigil y desaparece con ella. */
public interface VigilCreature {
    Mob asMob();

    void joinVigil(Vigil vigil, @Nullable LinkedBrazier target);

    /** Brasero al que va, para repartir los ataques; nulo si no va a por ninguno. */
    @Nullable LinkedBrazier target();

    /** Brasero al que está quitando calor en este tick. */
    @Nullable LinkedBrazier drainTarget();

    double drainPerSecond();

    /** Se deshace en copos durante dos segundos. */
    void dissolve();
}
