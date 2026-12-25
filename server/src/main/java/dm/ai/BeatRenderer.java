package dm.ai;

import dm.model.Direction;
import dm.model.EffectKind;
import dm.model.Entity;
import dm.model.Event;
import dm.model.Outcome;
import dm.state.WorldState;

import java.util.List;

/**
 * Turns a combat fact into the sentence the narrator is handed.
 *
 * <p>The whole of this class is m0-evaluation.md §4.4 fault 1. The engine used to hand over
 * "Vessk hits Roderick for 6 damage." and leave the narrator to work out that Roderick is the
 * person being spoken to. It got that mapping right once and wrong once in the same fight, and
 * the wrong one described the player throwing the skeleton across the room while the player's own
 * hit points drained on screen.
 *
 * <p>So the mapping stops being a judgement. The event carries both ids; the party is known; the
 * person is arithmetic.
 */
public final class BeatRenderer {

    private BeatRenderer() {
    }

    public static String render(WorldState state, Event.AttackResolved attack) {
        boolean actorIsPlayer = isParty(state, attack.actorId());
        boolean targetIsPlayer = isParty(state, attack.targetId());

        String actor = actorIsPlayer ? "You" : nameOf(state, attack.actorId());
        String target = address(state, attack.targetId());
        // An opportunity attack is the mover's choice as much as the swing: the beat says who
        // pulled away before it says who struck, or the narrator has a blow from nowhere.
        String lead = attack.economy() == dm.model.Economy.REACTION
                ? (targetIsPlayer ? "You pull away from " + nameOf(state, attack.actorId()) + ". "
                                  : capitalise(target) + " pulls away from "
                                          + address(state, attack.actorId()) + ". ")
                : "";
        return lead + swing(state, attack, actorIsPlayer, targetIsPlayer, actor, target);
    }

    private static String swing(WorldState state, Event.AttackResolved attack,
                                boolean actorIsPlayer, boolean targetIsPlayer, String actor,
                                String target) {

        if (!attack.hit() && attack.ranged()) {
            String verb = attack.attack().outcome() == Outcome.CRIT_FAIL
                    ? (actorIsPlayer ? "loose at %s and fumble the shot badly."
                                     : "looses at %s and fumbles the shot badly.")
                    : (actorIsPlayer ? "shoot at %s and miss." : "shoots at %s and misses.");
            return actor + " " + verb.formatted(target);
        }
        if (!attack.hit()) {
            String verb = attack.attack().outcome() == Outcome.CRIT_FAIL
                    ? (actorIsPlayer ? "swing at %s and fumble badly." : "swings at %s and fumbles badly.")
                    : (actorIsPlayer ? "swing at %s and miss." : "swings at %s and misses.");
            return actor + " " + verb.formatted(target);
        }

        String hit = attack.attack().isCrit()
                ? (actorIsPlayer ? "land a critical hit on %s for %d damage."
                                 : "lands a critical hit on %s for %d damage.")
                : attack.ranged()
                ? (actorIsPlayer ? "shoot %s for %d damage." : "shoots %s for %d damage.")
                : (actorIsPlayer ? "hit %s for %d damage." : "hits %s for %d damage.");

        // A kill replaces the wound clause; it does not replace the sentence. The killing blow
        // used to return "Vessk is killed by the blow." on its own, which is the one beat in the
        // game that dropped its attacker — leaving the narrator to guess who had swung, on the
        // most important beat of the fight. m2-evaluation.md §8. The guess it has to make on a
        // hit is the guess it got backwards in m0-evaluation.md §4.4.
        String outcome = attack.killed()
                ? (targetIsPlayer ? "You are killed by the blow."
                                  : capitalise(target) + " is killed by the blow.")
                : condition(state, attack.targetId(), targetIsPlayer);

        // Sneak Attack (or a goblin's advantage die) is said, not counted: the damage figure
        // already includes it.
        String sneak = attack.bonusDice().isPresent()
                ? (actorIsPlayer ? (attack.ranged() ? "Your arrow" : "Your blade")
                                   + " finds the gap in " + possessive(state, attack.targetId())
                                   + " guard. "
                                 : capitalise(nameOf(state, attack.actorId()))
                                   + " strikes where the guard is open. ")
                : "";
        // Undead Fortitude held: the blow was enough, and it is still standing.
        String fortitude = attack.fortitude()
                .filter(r -> r.outcome() == Outcome.SUCCESS).isPresent()
                ? capitalise(target) + " should have fallen, and does not. "
                : "";
        return actor + " " + hit.formatted(target, attack.damageDealt()) + " " + sneak
                + fortitude + outcome;
    }

    /**
     * A spell, whole (M5 phase 3b), in the same person rule as {@link #render}: who cast what at
     * whom, and what it did. A wound is described, never counted, as a swing's is.
     */
    public static String renderSpell(WorldState state, Event.SpellCast cast) {
        boolean actorIsPlayer = isParty(state, cast.actorId());
        boolean targetIsPlayer = isParty(state, cast.targetId());
        boolean self = cast.actorId().equals(cast.targetId());
        String actor = actorIsPlayer ? "You" : nameOf(state, cast.actorId());
        String target = self ? (actorIsPlayer ? "yourself" : "itself")
                : address(state, cast.targetId());
        String spell = cast.spell().label();
        String casts = actorIsPlayer ? " cast " : " casts ";
        if (cast.spell().shape() == dm.model.Spell.Shape.HEAL) {
            return actor + casts + spell + " on " + target + ", and wounds close. "
                    + condition(state, cast.targetId(), targetIsPlayer);
        }
        if (cast.spell().shape() == dm.model.Spell.Shape.WARD) {
            return actor + casts + spell + " on " + target
                    + ", and a shimmering ward settles around "
                    + (self ? (actorIsPlayer ? "you" : "it") : target) + ".";
        }
        String opening = actor + casts + spell + " at " + target;
        if (cast.hits() == 0 && cast.hpChange() < 0) {
            // Potent Cantrip: a miss or a save that still hurts.
            return opening + ", and it only grazes, for " + (-cast.hpChange()) + " damage. "
                    + (cast.killed()
                    ? (targetIsPlayer ? "You are killed by it."
                                      : capitalise(nameOf(state, cast.targetId())) + " is killed by it.")
                    : condition(state, cast.targetId(), targetIsPlayer));
        }
        if (cast.hits() == 0) {
            return opening + (cast.spell().shape() == dm.model.Spell.Shape.SAVE
                    ? ", and " + target + (targetIsPlayer ? " evade it." : " evades it.")
                    : ", and it misses.");
        }
        String landed = cast.spell().count() > 1 && cast.spell().shape()
                == dm.model.Spell.Shape.ATTACK
                ? ", and " + cast.hits() + " of " + cast.spell().count() + " strike for "
                : ", and it strikes for ";
        String outcome = cast.killed()
                ? (targetIsPlayer ? "You are killed by it."
                                  : capitalise(nameOf(state, cast.targetId())) + " is killed by it.")
                : condition(state, cast.targetId(), targetIsPlayer);
        return opening + landed + (-cast.hpChange()) + " damage. " + outcome;
    }

    /**
     * An area spell, whole: who cast it, then each creature caught and how it came out, a wound
     * described and never counted.
     */
    public static String renderArea(WorldState state, Event.AreaSpellCast cast) {
        boolean actorIsPlayer = isParty(state, cast.actorId());
        String actor = actorIsPlayer ? "You" : nameOf(state, cast.actorId());
        var out = new StringBuilder(actor + (actorIsPlayer ? " cast " : " casts ")
                + cast.spell().label() + ".");
        if (cast.hits().isEmpty()) {
            return out.append(" It catches nobody.").toString();
        }
        for (var hit : cast.hits()) {
            boolean player = isParty(state, hit.targetId());
            String who = player ? "You" : capitalise(nameOf(state, hit.targetId()));
            out.append(' ');
            if (hit.dealt() == 0) {
                out.append(who).append(player ? " are untouched." : " is untouched.");
                continue;
            }
            out.append(who).append(player ? " take " : " takes ").append(hit.dealt())
                    .append(" damage").append(hit.saved() ? ", half of it" : "").append(". ");
            out.append(hit.killed()
                    ? (player ? "You are killed by it." : who + " is killed by it.")
                    : condition(state, hit.targetId(), player));
        }
        return out.toString().trim();
    }

    /** A spider's poison, or any damage riding on a hit: "The poison burns you for 7." */
    public static String renderEffectDamage(WorldState state, dm.model.Event.EffectDamage hit) {
        boolean player = isParty(state, hit.targetId());
        String type = hit.damageType().name().toLowerCase(java.util.Locale.ROOT);
        String who = player ? "you" : nameOf(state, hit.targetId());
        if (hit.dealt() == 0) {
            return capitalise(who) + (player ? " shrug off the " : " shrugs off the ") + type + ".";
        }
        String line = "The " + type + " burns " + who + " for " + hit.dealt() + " more. ";
        if (hit.killed()) {
            return line + (player ? "You are killed by it." : capitalise(who) + " is killed by it.");
        }
        return line + condition(state, hit.targetId(), player);
    }

    /** Corrosive Form: "Your weapon pits and dulls." */
    public static String renderDulled(WorldState state, String holderId) {
        return isParty(state, holderId) ? "Your weapon pits and dulls where it struck the ooze."
                : capitalise(nameOf(state, holderId)) + "'s weapon pits and dulls.";
    }

    /** A pseudopod's acid on armor: "Your armor smokes and softens." */
    public static String renderCorroded(WorldState state, String holderId) {
        return isParty(state, holderId) ? "Your armor smokes and softens under the acid."
                : capitalise(nameOf(state, holderId)) + "'s armor smokes and softens.";
    }

    /** "Ithil spits a web at you." */
    public static String renderWeb(WorldState state, String spiderId, String targetId) {
        String target = isParty(state, targetId) ? "you" : nameOf(state, targetId);
        return capitalise(nameOf(state, spiderId)) + " spits a web at " + target + ".";
    }

    /** Tearing at a web: free, or still stuck. */
    public static String renderWebEscape(WorldState state, String actorId, boolean escaped) {
        boolean player = isParty(state, actorId);
        String who = player ? "You" : nameOf(state, actorId);
        if (escaped) {
            return who + (player ? " tear free of the web." : " tears free of the web.");
        }
        return who + (player ? " strain against the web and stay stuck."
                             : " strains against the web and stays stuck.");
    }

    /** Turn Undead, per creature: it flees, or it stands its ground; or the turning ends. */
    public static String renderTurned(WorldState state, String holderId, boolean turned) {
        String name = capitalise(nameOf(state, holderId));
        return turned ? name + " is turned, and flees." : name + " is not turned.";
    }

    /** The turning broken early, by a wound or by its turner falling. */
    public static String renderTurnEnded(WorldState state, String holderId) {
        return capitalise(nameOf(state, holderId)) + " stops fleeing.";
    }

    /** Concentration broken: what the caster was holding ends with it. */
    public static String renderConcentrationLost(WorldState state, String casterId,
                                                 dm.model.Spell spell) {
        return (isParty(state, casterId) ? "Your" : nameOf(state, casterId) + "'s")
                + " concentration breaks, and " + spell.label() + " ends.";
    }

    private static String possessive(WorldState state, String entityId) {
        return isParty(state, entityId) ? "your" : nameOf(state, entityId) + "'s";
    }

    /** A class feature used (M5 phase 3a), in the same person rule as {@link #render}. */
    public static String renderFeature(WorldState state, String actorId, dm.model.Feature feature) {
        boolean player = isParty(state, actorId);
        String who = player ? "You" : nameOf(state, actorId);
        return switch (feature) {
            case SECOND_WIND -> who + (player ? " catch your second wind. " : " catches a second wind. ")
                    + condition(state, actorId, player);
            case ACTION_SURGE -> who + (player ? " push past your limits, and have another action."
                                               : " pushes past its limits, and has another action.");
            case STEADY_AIM -> who + (player ? " plant your feet and steady your aim."
                                             : " plants its feet and steadies its aim.");
            case TURN_UNDEAD -> who + (player ? " raise your holy symbol and censure the dead."
                                              : " raises a holy symbol and censures the dead.");
            case PRESERVE_LIFE -> who + (player ? " call on the power to preserve life. "
                                                : " calls on the power to preserve life. ")
                    + condition(state, actorId, player);
            default -> who + (player ? " use " : " uses ") + feature.name().toLowerCase(java.util.Locale.ROOT)
                    .replace('_', ' ') + ".";
        };
    }

    /** Dash, Disengage or Dodge, in the same person rule as {@link #render}. */
    public static String renderAction(WorldState state, String actorId,
                                      dm.model.TurnAction action) {
        boolean player = isParty(state, actorId);
        String who = player ? "You" : nameOf(state, actorId);
        return who + " " + switch (action) {
            case DASH -> player ? "dash, covering twice the ground." : "dashes, covering twice the ground.";
            case DISENGAGE -> player ? "disengage, giving nothing an opening as you move."
                                     : "disengages, giving nothing an opening as it moves.";
            case DODGE -> player ? "fall into a defensive stance, watching every blow."
                                 : "falls into a defensive stance, watching every blow.";
        };
    }

    /** A shove, whole: who, what they tried, and whether it worked. */
    public static String renderShove(WorldState state, dm.model.Event.Shoved shove) {
        boolean player = isParty(state, shove.actorId());
        String who = player ? "You" : nameOf(state, shove.actorId());
        String target = address(state, shove.targetId());
        String tried = shove.mode() == dm.model.ShoveMode.PUSH
                ? (player ? "shove %s back" : "shoves %s back")
                : (player ? "try to knock %s down" : "tries to knock %s down");
        String result;
        if (!shove.succeeded()) {
            result = isParty(state, shove.targetId()) ? "You keep your footing."
                    : capitalise(target) + " keeps its footing.";
        } else if (shove.mode() == dm.model.ShoveMode.PUSH) {
            result = isParty(state, shove.targetId()) ? "You stagger a step back."
                    : capitalise(target) + " staggers a step back.";
        } else {
            result = isParty(state, shove.targetId()) ? "You go down."
                    : capitalise(target) + " goes down.";
        }
        return who + " " + tried.formatted(target) + ". " + result;
    }

    /** A grapple, whole: "You grab Vessk. It is held." / "Vessk twists out of your grip." */
    public static String renderGrapple(WorldState state, dm.model.Event.Grappled grab) {
        boolean player = isParty(state, grab.actorId());
        String who = player ? "You" : nameOf(state, grab.actorId());
        String target = address(state, grab.targetId());
        String tried = (player ? "grab for %s" : "grabs for %s").formatted(target);
        boolean targetIsPlayer = isParty(state, grab.targetId());
        String result = grab.succeeded()
                ? (targetIsPlayer ? "You are held fast." : capitalise(target) + " is held fast.")
                : (targetIsPlayer ? "You twist out of reach."
                        : capitalise(target) + " twists out of reach.");
        return who + " " + tried + ". " + result;
    }

    /** An incapacitated creature's turn: nothing it can do but let it go. */
    public static String renderLostTurn(WorldState state, String actorId) {
        return isParty(state, actorId) ? "It is your turn, and you cannot move a muscle."
                : nameOf(state, actorId) + " cannot move, and its turn passes.";
    }

    /** An attempt to break a grapple, and whether it worked. */
    public static String renderEscape(WorldState state, dm.model.Event.GrappleEscaped escape) {
        boolean player = isParty(state, escape.actorId());
        String who = player ? "You" : nameOf(state, escape.actorId());
        String grip = isParty(state, escape.grapplerId()) ? "your grip"
                : nameOf(state, escape.grapplerId()) + "'s grip";
        if (escape.escaped()) {
            return who + (player ? " break free of " : " breaks free of ") + grip + ".";
        }
        return who + (player ? " strain against " : " strains against ") + grip
                + (player ? " and stay held." : " and stays held.");
    }

    /**
     * A condition landing or ending, in plain words and never with a duration (M5 spec §6):
     * "You are paralyzed." / "Vessk is no longer frightened."
     */
    public static String renderCondition(WorldState state, String holderId, EffectKind kind,
            boolean landed) {
        boolean player = isParty(state, holderId);
        String who = player ? "You are" : nameOf(state, holderId) + " is";
        return who + (landed ? " " : " no longer ") + kind.word() + ".";
    }

    public static String renderStand(WorldState state, String actorId) {
        return isParty(state, actorId) ? "You get back to your feet."
                : nameOf(state, actorId) + " gets back to its feet.";
    }

    /**
     * The skeleton closing into reach. Same person rule as {@link #render}: second person when the
     * party is the target, by name otherwise.
     */
    public static String renderClose(WorldState state, String actorId, String targetId) {
        return nameOf(state, actorId) + " closes the distance to " + address(state, targetId) + ".";
    }

    /**
     * The skeleton advancing but not yet in reach. Same person rule as {@link #renderClose}.
     */
    public static String renderAdvance(WorldState state, String actorId, String targetId) {
        return nameOf(state, actorId) + " advances toward " + address(state, targetId) + ".";
    }

    /** A monster leaving the fight through a door. */
    public static String renderFlee(WorldState state, String actorId, Direction direction) {
        return nameOf(state, actorId) + " flees through the " + direction.lowerName() + " door.";
    }

    /** The board goes away after this line. A missed attack roll can still be the killing blow. */
    public static String clearingVictory(Entity foe, List<Event> turn) {
        for (var event : turn.reversed()) {
            switch (event) {
                case Event.AttackResolved a when a.killed() && foe.id().equals(a.targetId()) -> {
                    return (a.ranged() ? "Your shot" : "Your blow") + " kills " + foe.name() + ".";
                }
                case Event.SpellCast c when c.killed() && foe.id().equals(c.targetId()) -> {
                    String hit = c.hits() == 0 ? "A graze from your " : "Your ";
                    return hit + c.spell().label() + " kills " + foe.name() + ".";
                }
                case Event.AreaSpellCast c when c.hits().stream()
                        .anyMatch(h -> h.killed() && foe.id().equals(h.targetId())) -> {
                    return "Your " + c.spell().label() + " kills " + foe.name() + ".";
                }
                default -> { }
            }
        }
        return foe.name() + " falls dead in the clearing.";
    }

    /** A monster stepping back out of reach, or to where its bow is best. */
    public static String renderWithdraw(WorldState state, String actorId, String fromId) {
        return nameOf(state, actorId) + " falls back from " + address(state, fromId) + ".";
    }

    private static String address(WorldState state, String entityId) {
        return isParty(state, entityId) ? "you" : nameOf(state, entityId);
    }

    private static boolean isParty(WorldState state, String entityId) {
        return state.party().stream().anyMatch(m -> m.entityId().equals(entityId));
    }

    private static String nameOf(WorldState state, String entityId) {
        return state.find(entityId).map(Entity::name).orElse(entityId);
    }

    /**
     * How hurt something looks. Never a number — {@code dm.md} forbids hit points said aloud, and
     * a fraction in the beat is an invitation to read one out. Combat beats and {@code ## The party}
     * share this; a second table is how a creature is bloodied in one block and badly hurt in the
     * other.
     */
    public static String condition(Entity entity) {
        double left = (double) entity.hp() / Math.max(entity.maxHp(), 1);
        if (left > 0.7) {
            return "barely marked";
        }
        if (left > 0.4) {
            return "bloodied";
        }
        if (left > 0.15) {
            return "badly hurt";
        }
        return "barely standing";
    }

    private static String condition(WorldState state, String entityId, boolean isPlayer) {
        var entity = state.find(entityId).orElse(null);
        if (entity == null) {
            return "";
        }
        String band = condition(entity);
        return isPlayer
                ? "You are now " + band + "."
                : capitalise(entity.name()) + " is now " + band + ".";
    }

    private static String capitalise(String text) {
        return text.isEmpty() ? text : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
