package dm.model;

import java.util.Optional;

/**
 * A spell the engine can cast (M5 phase 3b, spec §3 items 3 and 11), transcribed from SRD 5.2.1 at
 * the numbers a level 3 caster casts it with. Closed, like every enum the engine reads: what a
 * spell does lives in {@code CombatEngine}, and here is only what it is.
 *
 * <p>Ranges are in squares of 5 feet; a touch is 1. Magic Missile's darts and Scorching Ray's
 * rays all go at the one creature named. An area spell ({@link #area()}) is aimed at a square,
 * and hits every creature in the footprint the server computes ({@code m5c.23}).
 */
public enum Spell {
    /** Cantrip. Ranged spell attack, 120 ft, 1d10 fire. */
    FIRE_BOLT(0, Casting.ACTION, Shape.ATTACK, 24, "1d10", DamageType.FIRE, null, 1, false),
    /** Cantrip. Ranged spell attack, 60 ft, 1d8 cold; speed -10 ft until the caster's next turn. */
    RAY_OF_FROST(0, Casting.ACTION, Shape.ATTACK, 12, "1d8", DamageType.COLD, null, 1, false),
    /** Cantrip. DEX save, 60 ft, 1d8 radiant; nothing on a success. */
    SACRED_FLAME(0, Casting.ACTION, Shape.SAVE, 12, "1d8", DamageType.RADIANT, Ability.DEX, 1,
            false),
    /** Level 1. Three darts of 1d4+1 force that never miss. */
    MAGIC_MISSILE(1, Casting.ACTION, Shape.AUTO_HIT, 24, "1d4", DamageType.FORCE, null, 3, false),
    /** Level 1. Ranged spell attack, 120 ft, 4d6 radiant; the next attack against it has
     *  advantage, until the end of the caster's next turn. */
    GUIDING_BOLT(1, Casting.ACTION, Shape.ATTACK, 24, "4d6", DamageType.RADIANT, null, 1, false),
    /** Level 1. Touch: 2d8 + the casting ability's modifier. */
    CURE_WOUNDS(1, Casting.ACTION, Shape.HEAL, 1, "2d8", null, null, 1, false),
    /** Level 1. Bonus action, 60 ft: 2d4 + the casting ability's modifier. */
    HEALING_WORD(1, Casting.BONUS_ACTION, Shape.HEAL, 12, "2d4", null, null, 1, false),
    /** Level 1. Bonus action, 60 ft, concentration up to 10 minutes: +2 AC. */
    SHIELD_OF_FAITH(1, Casting.BONUS_ACTION, Shape.WARD, 12, null, null, null, 1, true),
    /** Level 2. Three rays, a ranged spell attack each, 120 ft, 2d6 fire a hit. */
    SCORCHING_RAY(2, Casting.ACTION, Shape.ATTACK, 24, "2d6", DamageType.FIRE, null, 3, false),
    /**
     * Level 1. A reaction when hit by an attack: +5 AC until the start of the caster's next turn,
     * against the triggering attack too. Asked in the dice tray, never offered on the bar.
     */
    SHIELD(1, Casting.REACTION, Shape.WARD, 0, null, null, null, 1, false),
    /** Level 1. A 15-foot cone from the caster: DEX save, 3d6 fire, half on a success. */
    BURNING_HANDS(1, Casting.ACTION, Shape.SAVE, 0, "3d6", DamageType.FIRE, Ability.DEX, 1,
            false, Area.CONE, 3),
    /** Level 2. A 10-foot-radius sphere within 60 ft: CON save, 3d8 thunder, half on a success. */
    SHATTER(2, Casting.ACTION, Shape.SAVE, 12, "3d8", DamageType.THUNDER, Ability.CON, 1, false,
            Area.SPHERE, 2);

    /**
     * The template an area spell fills (SRD 5.2.1 "Area of Effect"), on squares. A line and a cube
     * arrive with the first spell that uses one.
     */
    public enum Area {
        /** One creature, named. */
        NONE,
        /** From the caster, toward one of eight neighbouring squares; as wide as it is far. */
        CONE,
        /** Around a point in range: every square within the radius. */
        SPHERE
    }

    /** What casting it spends. */
    public enum Casting { ACTION, BONUS_ACTION, REACTION }

    /** How it reaches its target. */
    public enum Shape {
        /** A spell attack roll against AC, per {@link #count()}. */
        ATTACK,
        /** The target saves against the caster's spell save DC. */
        SAVE,
        /** Hits without a roll. */
        AUTO_HIT,
        /** Restores hit points to a willing creature. */
        HEAL,
        /** An effect on an ally, held by concentration. */
        WARD
    }

    private final int level;
    private final Casting casting;
    private final Shape shape;
    private final int rangeSquares;
    private final String dice;
    private final DamageType damageType;
    private final Ability save;
    private final int count;
    private final boolean concentration;
    private final Area area;
    private final int areaSquares;

    Spell(int level, Casting casting, Shape shape, int rangeSquares, String dice,
          DamageType damageType, Ability save, int count, boolean concentration) {
        this(level, casting, shape, rangeSquares, dice, damageType, save, count, concentration,
                Area.NONE, 0);
    }

    Spell(int level, Casting casting, Shape shape, int rangeSquares, String dice,
          DamageType damageType, Ability save, int count, boolean concentration, Area area,
          int areaSquares) {
        this.area = area;
        this.areaSquares = areaSquares;
        this.level = level;
        this.casting = casting;
        this.shape = shape;
        this.rangeSquares = rangeSquares;
        this.dice = dice;
        this.damageType = damageType;
        this.save = save;
        this.count = count;
        this.concentration = concentration;
    }

    /** 0 for a cantrip, which spends no slot. */
    public int level() {
        return level;
    }

    public Casting casting() {
        return casting;
    }

    public Shape shape() {
        return shape;
    }

    public int rangeSquares() {
        return rangeSquares;
    }

    /** Damage or healing dice; empty for a ward. */
    public Optional<String> dice() {
        return Optional.ofNullable(dice);
    }

    public Optional<DamageType> damageType() {
        return Optional.ofNullable(damageType);
    }

    public Optional<Ability> save() {
        return Optional.ofNullable(save);
    }

    /** Attacks, darts or rays: how many times the dice are thrown. */
    public int count() {
        return count;
    }

    public boolean concentration() {
        return concentration;
    }

    public Area area() {
        return area;
    }

    /** A cone's length, a sphere's radius, in squares. */
    public int areaSquares() {
        return areaSquares;
    }

    /** On allies (heals and wards) or on foes. */
    public boolean onAllies() {
        return shape == Shape.HEAL || shape == Shape.WARD;
    }

    /** As a person says it: "Shield of Faith". */
    public String label() {
        var words = name().toLowerCase(java.util.Locale.ROOT).split("_");
        var out = new StringBuilder();
        for (var word : words) {
            if (!out.isEmpty()) {
                out.append(' ');
            }
            out.append(word.equals("of") ? word
                    : Character.toUpperCase(word.charAt(0)) + word.substring(1));
        }
        return out.toString();
    }

    /** Magic Missile's +1 a dart; every other spell adds nothing to its dice but healing does. */
    public int flatPerThrow() {
        return this == MAGIC_MISSILE ? 1 : 0;
    }
}
