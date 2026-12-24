package com.marcsanz.dev.solsticevigil;

/** Todos los números del juego, juntos para poder ajustarlos. 1 segundo = 20 ticks. */
public final class Balance {
    // Hogar
    public static final double MAX_FUEL = 200;
    public static final double START_FUEL = 100;
    public static final int FUEL_COAL = 20;
    public static final int FUEL_COAL_BLOCK = 180;
    /** Distancia máxima al Hogar para pulsar «Empezar». */
    public static final double START_REACH = 20;
    public static final int VICTORIOUS_TICKS = 60 * 20;
    public static final int ABANDON_HOLD_TICKS = 3 * 20;

    // Braseros
    public static final double MAX_HEAT = 100;
    public static final int MAX_BRAZIERS = 4;
    public static final double BRAZIER_MIN_DISTANCE = 8;
    public static final double BRAZIER_MAX_DISTANCE = 24;
    public static final int BRAZIER_MAX_HEIGHT = 8;

    // Brasa
    public static final double EMBER_FUEL_COST = 5;
    /** Espera entre un carbón y el siguiente: da 2,5 por segundo, más del doble de lo que se suele gastar. */
    public static final int COAL_WAIT_TICKS = 8 * 20;
    public static final double EMBER_HEAT = 50;
    public static final int EMBER_TICKS = 30 * 20;
    public static final int EMBER_WARNING_TICKS = 5 * 20;
    public static final double EMBER_REPEL_RADIUS = 4;

    // Vigil: duraciones y consumo por segundo
    public static final int KINDLING_TICKS = 10 * 20;
    public static final int DUSK_TICKS = 180 * 20;
    public static final int MIDNIGHT_TICKS = 180 * 20;
    public static final int COLDEST_HOUR_TICKS = 120 * 20;
    public static final int ENDING_TICKS = 10 * 20;
    public static final double DUSK_HEAT_LOSS = 0.5;
    public static final double MIDNIGHT_HEAT_LOSS = 0.75;
    public static final double COLDEST_HOUR_HEAT_LOSS = 1.0;
    public static final double HEARTH_FUEL_LOSS = 0.25;

    // Participantes y derrota
    public static final double JOIN_RADIUS = 48;
    public static final double PRESENT_RADIUS = 64;
    public static final int MAX_DIFFICULTY_PLAYERS = 8;
    public static final int DIFFICULTY_REFRESH_TICKS = 5 * 20;
    public static final int NO_FUEL_LOSS_TICKS = 20 * 20;
    public static final int NO_FLAME_LOSS_TICKS = 20 * 20;
    public static final int ABSENCE_LOSS_TICKS = 30 * 20;
    public static final double MIN_VIGIL_DISTANCE = 96;

    // Aparición
    public static final int SPAWN_INTERVAL_TICKS = 15 * 20;
    /** Primera oleada de la noche. */
    public static final int FIRST_WAVE_TICKS = 2 * 20;
    /** Si no queda ninguna criatura, la siguiente oleada llega como mucho en este tiempo: así no hay ratos muertos. */
    public static final int EMPTY_WAVE_TICKS = 3 * 20;
    public static final int MAX_CREATURES = 14;
    public static final double SPAWN_MIN_DISTANCE = 16;
    public static final double SPAWN_MAX_DISTANCE = 24;
    public static final double SPAWN_PLAYER_DISTANCE = 10;
    /** Cuánto más lejos del Hogar que el propio brasero deben aparecer. */
    public static final double SPAWN_OUTSIDE = 11;
    public static final int SPAWN_ATTEMPTS = 40;
    public static final int STUCK_TICKS = 15 * 20;
    public static final int DISSOLVE_TICKS = 2 * 20;

    // Apagavelas
    public static final double WICKSNUFFER_HEALTH = 14;
    public static final double WICKSNUFFER_SPEED = 0.23 * 1.15;
    public static final double WICKSNUFFER_DAMAGE = 2;
    public static final double WICKSNUFFER_RANGE = 2;
    public static final double WICKSNUFFER_DRAIN = 3;
    public static final int WICKSNUFFER_INHALE_TICKS = 20;
    public static final int WICKSNUFFER_FLEE_TICKS = 3 * 20;
    public static final int WICKSNUFFER_DEFEND_TICKS = 4 * 20;
    public static final int MAX_BLOWERS_PER_BRAZIER = 2;

    // Robabrasas
    public static final double CINDERTHIEF_HEALTH = 10;
    /** La velocidad real crece con el cuadrado de este valor: unos 5,3 bloques por segundo, algo menos que un jugador corriendo. */
    public static final double CINDERTHIEF_SPEED = 0.35;
    public static final double CINDERTHIEF_SIGHT = 20;
    public static final double CINDERTHIEF_REACH = 1.5;
    public static final int CINDERTHIEF_SCREECH_TICKS = 15;
    public static final int ROBBED_GRACE_TICKS = 8 * 20;
    /** Robabrasas nuevos en cada oleada. No ocupan sitio de las demás criaturas. */
    public static final int THIEVES_PER_WAVE = 2;
    public static final int MAX_THIEVES = 10;

    /** Sin Brasa a la vista ronda a esta distancia, listo para saltar. */
    public static final double CINDERTHIEF_STALK_MIN = 6;
    public static final double CINDERTHIEF_STALK_MAX = 9;
    /** Si alguien se le echa encima, esquiva un momento; después se cansa y se le puede alcanzar. */
    public static final double CINDERTHIEF_DODGE_DISTANCE = 4.5;
    public static final int CINDERTHIEF_DODGE_TICKS = 24;
    public static final int CINDERTHIEF_TIRED_TICKS = 60;
    public static final double SQUEAL_DISTANCE = 9;
    public static final int SQUEAL_PAUSE_TICKS = 30 * 20;

    // Cargahielo
    public static final double RIMEHAULER_HEALTH = 40;
    public static final double RIMEHAULER_SPEED = 0.23 * 0.84;
    public static final double RIMEHAULER_DAMAGE = 3;
    public static final double RIMEHAULER_RANGE = 2.4;
    public static final int RIMEHAULER_PREPARE_TICKS = 2 * 20;
    /** Hielo de un brasero sellado y lo que quita cada golpe: 5 golpes, o 2 con un pico. */
    public static final int SEAL_STRENGTH = 10;
    public static final int SEAL_HIT = 2;
    public static final int SEAL_PICK_HIT = 5;
    public static final int SEAL_HIT_COOLDOWN = 7;

    // Vieja Escarcha
    public static final double RIME_START_DISTANCE = 32;
    public static final double RIME_MAX_DISTANCE = 36;
    public static final double RIME_REACH = 2;
    public static final double RIME_SPEED = 0.35;
    public static final double RIME_AURA = 5;
    public static final int RIME_FREEZE_PER_TICK = 4;
    public static final int RIME_EXHALE_TICKS = 20 * 20;
    public static final int RIME_EXHALE_WARNING = 2 * 20;
    public static final double RIME_EXHALE_HEAT = 15;
    public static final double RIME_FUEL_DRAIN = 10;
    public static final double RIME_FEED_RANGE = 4;
    public static final double RIME_PUSH = 4;
    public static final int RIME_PUSH_TICKS = 10;
    public static final int RIME_STUN_TICKS = 3 * 20;
    public static final int RIME_EMBERS = 10;
    public static final int RIME_EMBERS_PER_PLAYER = 3;
    public static final int RIME_MAX_EMBERS = 24;

    /** Lo que tarda en derretirse del todo, a la vista de todos. */
    public static final int RIME_MELT_TICKS = 4 * 20;

    // Puntos de la hoja de estadísticas
    public static final int SCORE_WIN = 500;
    public static final int SCORE_KILL = 10;
    public static final int SCORE_RIME = 300;
    public static final int SCORE_RECOVERED = 20;
    public static final int SCORE_LIT = 50;
    public static final int SCORE_STOLEN = 20;
    public static final int SCORE_OUT = 30;
    public static final int SCORE_FROZEN = 15;
    public static final int SCORE_DEFEAT = 100;

    private Balance() {}
}
