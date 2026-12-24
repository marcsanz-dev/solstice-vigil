package com.marcsanz.dev.solsticevigil.vigil;

/** Lo que se apunta en la hoja de estadísticas. El orden se guarda con el mundo: los nuevos van siempre al final. */
public enum Stat {
    SWORD, BOW, OTHER,
    WICKSNUFFER, CINDERTHIEF, RIMEHAULER, RIME,
    STOLEN, RECOVERED, OUT, FROZEN;

    public static final int COUNT = values().length;
}
