package dm.sim;

import dm.engine.RandomDiceRoller;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * The same questions the Python sim asks, with the same definitions, answered by the engine.
 *
 * <p>Every fight has its own seeded roller, keyed by what is being measured and the fight's
 * index, so a run is repeatable however the parallel stream schedules it.
 */
final class Tables {

    static final long SEED = 20260909L;
    static final double DOUBT_LO = 0.40;
    static final double DOUBT_HI = 0.70;

    /** Python's delve arithmetic: two rests of 4, two potions of 8. */
    static final int REST = 4;
    static final int RESTS = 2;
    static final int POTION = 8;
    static final int POTIONS = 2;

    private final Harness harness;
    private final int heroMax;

    Tables(Harness harness) {
        this.harness = harness;
        this.heroMax = harness.heroMax();
    }

    int heroMax() {
        return heroMax;
    }

    /** Fraction of {@code n} fights the hero walks out of, starting at {@code hp}. */
    double survival(Stage stage, int hp, int n, HeroPolicy policy) {
        long key = key(stage.name(), hp);
        long alive = IntStream.range(0, n).parallel()
                .filter(i -> harness.fight(stage, hp, policy,
                        RandomDiceRoller.seeded(seed(key, i))) > 0)
                .count();
        return (double) alive / n;
    }

    record Window(Map<Integer, Double> curve, int fiftyAt, Integer lo, Integer hi) {
        String label() {
            return lo == null ? "none" : lo + "–" + hi;
        }
    }

    /**
     * Python's {@code doubt_window}: survival at every starting hp from 1 to full; the window is
     * the lowest to the highest hp whose survival sits in 40–70%; the 50% point is the hp whose
     * survival is nearest a half, the lower hp on a tie.
     */
    Window doubtWindow(Stage stage, int n, HeroPolicy policy) {
        var curve = new TreeMap<Integer, Double>();
        for (int hp = 1; hp <= heroMax; hp++) {
            curve.put(hp, survival(stage, hp, n, policy));
        }
        Integer lo = null;
        Integer hi = null;
        int fifty = 1;
        for (var e : curve.entrySet()) {
            double p = e.getValue();
            if (p >= DOUBT_LO && p <= DOUBT_HI) {
                lo = lo == null ? e.getKey() : lo;
                hi = e.getKey();
            }
            if (Math.abs(p - 0.5) < Math.abs(curve.get(fifty) - 0.5)) {
                fifty = e.getKey();
            }
        }
        return new Window(curve, fifty, lo, hi);
    }

    record Delve(double lostPct, double meanHpLeft, double meanItemsUnspent) {
    }

    /**
     * Python's {@code delve}: fights in order, and before each one heal while below 80% and
     * something is left — a rest if it would not overheal, else a potion if it would not waste
     * more than two. Rests and potions are arithmetic here (M5 spec §9a); only the fights go through the
     * engine.
     */
    Delve delve(List<String> plan, Map<String, Stage> ladder, int n) {
        return delve(plan, ladder, n, false);
    }

    /**
     * {@link #delve}, with {@code potionsInCombat} carrying the potions into the fights instead
     * (M5 phase 1, P1-Q3): rests stay arithmetic between fights, and the hero drinks mid-fight as
     * {@link HeroPolicy#TACTICAL} decides. The same seeds as the arithmetic delve, so the two
     * rows differ by the potion and the policy, not by the dice.
     */
    Delve delve(List<String> plan, Map<String, Stage> ladder, int n, boolean potionsInCombat) {
        long key = key(String.join(",", plan), 0);
        record Outcome(int hp, int spare) {
        }
        var outcomes = IntStream.range(0, n).parallel().mapToObj(i -> {
            var dice = RandomDiceRoller.seeded(seed(key, i));
            int hp = heroMax;
            int rests = RESTS;
            int potions = POTIONS;
            for (var fight : plan) {
                while (hp < heroMax * 0.8 && (rests > 0 || potions > 0)) {
                    if (rests > 0 && hp + REST <= heroMax) {
                        hp += REST;
                        rests--;
                    } else if (!potionsInCombat && potions > 0 && hp + POTION <= heroMax + 2) {
                        hp = Math.min(heroMax, hp + POTION);
                        potions--;
                    } else {
                        break;
                    }
                }
                if (potionsInCombat) {
                    var result = harness.fight(ladder.get(fight), hp, potions,
                            HeroPolicy.TACTICAL, dice);
                    hp = result.hp();
                    potions = result.potions();
                } else {
                    hp = harness.fight(ladder.get(fight), hp, HeroPolicy.ROSTER_ORDER, dice);
                }
                if (hp <= 0) {
                    return new Outcome(0, rests + potions);
                }
            }
            return new Outcome(hp, rests + potions);
        }).toList();

        var survived = outcomes.stream().filter(o -> o.hp() > 0).toList();
        double lost = 100.0 * (n - survived.size()) / n;
        return new Delve(lost,
                survived.stream().mapToInt(Outcome::hp).average().orElse(0),
                survived.stream().mapToInt(Outcome::spare).average().orElse(0));
    }

    /**
     * M5 phase 3a: a full clear of one generated site, its fights in order, with the hero's two
     * potions carried into them and drunk as {@code policy} decides, and its counted features
     * (Second Wind, Action Surge) carried from fight to fight. Between fights, while below 80% or
     * with a feature spent, the hero rests as M4's rest does: 4 hp and one use of each feature
     * back, twice a delve.
     */
    Delve siteDelve(Sites.Site site, int n, HeroPolicy policy) {
        long key = key("site " + site.seed() + " " + policy, 0);
        record Outcome(int hp, int spare) {
        }
        var outcomes = IntStream.range(0, n).parallel().mapToObj(i -> {
            var dice = RandomDiceRoller.seeded(seed(key, i));
            int hp = heroMax;
            int rests = RESTS;
            int potions = POTIONS;
            Map<dm.model.Feature, Integer> uses = Map.of();
            Map<Integer, Integer> slots = null;
            boolean first = true;
            for (var fight : site.fights()) {
                boolean spent = uses.entrySet().stream()
                        .anyMatch(e -> e.getKey().restRegains() > 0
                                && e.getValue() < e.getKey().uses());
                if (!first && rests > 0 && (hp < heroMax * 0.8 || spent)) {
                    hp = Math.min(heroMax, hp + REST);
                    rests--;
                    var back = new java.util.EnumMap<dm.model.Feature, Integer>(
                            dm.model.Feature.class);
                    uses.forEach((f, left) -> back.put(f, Math.min(f.uses(),
                            left + f.restRegains())));
                    // Arcane Recovery, as GameEngine.rest has it: once, slot levels adding to 2.
                    if (slots != null && back.getOrDefault(dm.model.Feature.ARCANE_RECOVERY, 0) > 0) {
                        var full = harness.definition(harness.heroId()).spellcasting().slots();
                        var next = new java.util.HashMap<>(slots);
                        int budget = 2;
                        for (int level = 5; level >= 1; level--) {
                            while (level <= budget && next.getOrDefault(level, 0)
                                    < full.getOrDefault(level, 0)) {
                                next.merge(level, 1, Integer::sum);
                                budget -= level;
                            }
                        }
                        if (!next.equals(slots)) {
                            back.put(dm.model.Feature.ARCANE_RECOVERY, 0);
                            slots = next;
                        }
                    }
                    uses = back;
                }
                first = false;
                var result = harness.fight(fight, hp, potions, uses, slots, policy, dice);
                hp = result.hp();
                potions = result.potions();
                uses = result.uses();
                slots = result.slots().isEmpty() ? null : result.slots();
                if (hp <= 0) {
                    return new Outcome(0, rests + potions);
                }
            }
            return new Outcome(hp, rests + potions);
        }).toList();

        var survived = outcomes.stream().filter(o -> o.hp() > 0).toList();
        double lost = 100.0 * (n - survived.size()) / n;
        return new Delve(lost,
                survived.stream().mapToInt(Outcome::hp).average().orElse(0),
                survived.stream().mapToInt(Outcome::spare).average().orElse(0));
    }

    private static long key(String name, int hp) {
        return SEED * 31 + name.hashCode() * 1_000_003L + hp;
    }

    /** SplitMix64's finaliser, so neighbouring indices get unrelated streams. */
    private static long seed(long key, int index) {
        long z = key + 0x9E3779B97F4A7C15L * (index + 1L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
