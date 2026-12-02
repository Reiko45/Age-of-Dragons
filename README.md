# Age of Dragons

A NeoForge **1.21.1** mod that adds wild, fire-breathing dragons in **five tiers**. Each tier is bigger, hits
harder and has more health than the one before it. Tier 5 is the strongest. Dragons spawn at a random tier, and they
**grow up through the tiers** as they hunt.

Requires **NeoForge 21.1.x** and **GeckoLib 4.9.x** (`geckolib-neoforge-1.21.1`).

![All five tiers in game, tier 1 on the left to tier 5 on the right, each with a villager for scale](docs/ingame_tier_lineup.png)

| | |
|---|---|
| ![A tier 3 Wyrm (Skyrim-dragon sized) next to a villager](docs/ingame_wyrm_vs_villager.png) | ![A tier 5 Ancient Dragon next to a villager](docs/ingame_ancient_vs_villager.png) |
| ![Tier 4 Elder Dragon flying](docs/ingame_elder_dragon_flying.png) | ![Tier 5 Ancient Dragon at night with glowing veins and eyes](docs/ingame_ancient_dragon_night.png) |

| | |
|---|---|
| ![A Wyrm breathing a stream of fire](docs/ingame_fire_breath.png) | ![An Ancient Dragon breathing blue soul fire from the air](docs/ingame_blue_fire_breath.png) |
| ![A Wyrm breathing fire at night](docs/ingame_fire_breath_night.png) | ![Fire rolling toward you when a dragon breathes at you](docs/ingame_fire_breath_head_on.png) |

![The five tier models in Blockbench](docs/blockbench_tiers.png)

## The tiers

| Tier | Name | Size (back height / length / wingspan) | Health | Bite | Armor / Toughness | Fire breath (per hit) | Breath length |
|---|---|---|---|---|---|---|---|
| 1 | Whelp | 2.2 / 8 / 6 blocks | 200 | 6 | 4 / 0 | 2 | 10 blocks |
| 2 | Drake | 2.8 / 13 / 13 blocks | 500 | 10 | 8 / 2 | 3 | 13 blocks |
| 3 | Wyrm | 3.5 / 16 / 16 blocks | 1000 | 15 | 12 / 4 | 4.5 | 17 blocks |
| 4 | Elder Dragon | 4.4 / 21 / 21 blocks | 1500 | 22 | 16 / 8 | 6.5 | 22 blocks |
| 5 | Ancient Dragon | 5.6 / 26 / 25 blocks | 2000 | 30 | 20 / 12 | 9 | 28 blocks |

Sizes are Skyrim-like: a player is 1.8 blocks tall, so even a Whelp's back is above your head, and a tier 3 Wyrm is
about the size of a Skyrim dragon. Hitboxes cover the body (3.4 × 2.7 blocks for tier 1, up to 6.1 × 4.9 for tier 5);
the neck, tail and wings reach well beyond them. Bigger dragons step, flap and sway more slowly.

For comparison, the Ender Dragon has 200 health and the Wither has 300. Vanilla Minecraft caps max health at 1024,
so the mod raises that cap at startup (through an access transformer). Tier 4 and 5 really get 1500 and 2000 health.
No other mob's health changes. Size uses vanilla's `scale` attribute, so the hitbox, the model and the shadow all grow
together.

Every number (health, damage, armor, size, speed, breath length and damage, XP, spawn weights, growth) is in
`config/age_of_dragons-common.toml`. Each tier's size is its `size` setting (1.0 = a 1.6 × 1.3 block hitbox; defaults
2.1 / 2.4 / 2.7 / 3.2 / 3.8).

## Behavior

- **Hostile.** Dragons attack players. They also hunt animals (configurable), which feeds their growth.
- **Flight.** Dragons take off when their target is above them, far away or unreachable on foot. In the air they
  circle the target, stop now and then to hover, turn toward it and breathe fire down on it, then dive in for a bite
  and climb away. They land again after a while.
- **Fire breath.** A long stream of real fire (the same animated flames as burning blocks) pours out of the dragon's
  mouth. It leaves the jaws as a narrow, white-hot jet, travels out, and billows into flames that lick upward, with a
  ragged, flickering end. Each flame keeps flying the way it left the mouth, so the stream sweeps in arcs when the
  head moves, and keeps burning out after the dragon stops breathing. No particles. The fire goes where the dragon's
  head points, and only what the visible flames touch gets hurt: the damage reaches as far as the flames have
  travelled, through a 15° cone, igniting everything it touches, and sets blocks on fire if the `mobGriefing` gamerule
  is on. A dragon has to turn and face its prey to burn it, and it can tilt its head far down to breathe at prey below
  it. While it breathes, its head stays locked on where it is looking whatever pose its body is in (hovering rears the
  body up, for example), so the fire you see is exactly where the damage goes. Anything set alight keeps burning for a few seconds after it leaves the fire, as with vanilla fire, so a mob can
  still die of its burns after the stream has moved on. Tier 5 breathes blue soul fire.
- **Melee.** Bite and claw damage scale with tier. Reach grows with the dragon's size.
- **Growth.** A kill gives growth points equal to the victim's max health (×2 for players), plus +1 point every 30
  seconds. 150 / 400 / 900 / 2000 points take a dragon to tier 2 / 3 / 4 / 5. Growing up fully heals the dragon, and
  it roars and grows in size. A dragon only grows if it has room to.
- **Spawning.** Dragons spawn in mountains, badlands and windswept biomes, wherever they have room to stand (weights 45/28/15/8/4 for tiers 1–5). In the
  Nether they spawn in basalt deltas and soul sand valleys, always tier 3 or higher. Tier 4–5 dragons and dragons that
  have grown never despawn.
- **Loot.** Dragon scales (1–2 at tier 1 up to 8–12 at tier 5, plus Looting) and XP (20 up to 400).

## Sounds

Dragons **roar** when they spot a player, when they grow a tier, and now and then while idle (at most once every
8 seconds, and never in the middle of a fire breath), rearing their head with their jaws wide and wings flared. Bigger dragons roar deeper and a little louder,
and roars carry up to 80 blocks. How loud the roar is up close is the `roarVolume` setting in
`config/age_of_dragons-common.toml` (default 0.45; 1.0 = full volume). Hurt, death and wing-flap sounds are vanilla's.

Roar: "Epic Dragon Roar" by Dragon Studio (Pixabay sound effect #364481), used under the
Pixabay Content License. File: `src/main/resources/assets/age_of_dragons/sounds/dragon/roar.ogg` (mono Ogg Vorbis, so
Minecraft plays it positionally); the event is `age_of_dragons:dragon.roar` in `sounds.json`.

## Spawning dragons for testing

- One spawn egg per tier in the *Age of Dragons* creative tab.
- `/summon age_of_dragons:dragon ~ ~ ~ {Tier:5}` (use `Tier:1`–`Tier:5`; leave it out for a random tier).

## The models (GeckoLib + Blockbench)

Each tier has its own model, so the tiers look different and not just bigger:

| Tier | Look |
|---|---|
| 1 Whelp | Baby proportions: big head and eyes, stubby wings, horn nubs. Green. |
| 2 Drake | Sleek: swept-back horns, ear fins, a fin along the tail and a spade tip. Blue. |
| 3 Wyrm | Muscular: four horns, cheek spikes, big back spikes, spiked spade tail. Red. |
| 4 Elder Dragon | Armored: six-horn crown, chin spikes, shoulder armor and back plates, four-fingered wings, bladed tail, battle scars, glowing runes. Purple. |
| 5 Ancient Dragon | Colossal: eight-horn crown and a nose horn, neck frills, heavy plates, tattered wings, spiked club tail, glowing veins. Gold. |

All models have teeth, a tongue, nostrils, brows, clawed three-toed feet, digitigrade hind legs, and bat-style wings
with finger bones and scalloped membranes. Eyes glow in the dark through `tier_N_glowmask.png`. The models are built
at 2× resolution (32 model pixels per block) and drawn at half size, which gives twice the detail of a vanilla mob.

| File | What it is |
|---|---|
| `blockbench/dragon_tier_N.bbmodel` | **Blockbench projects** (GeckoLib format), one per tier, with the texture and all 7 animations. Open them in Blockbench with the *GeckoLib Models & Animations* plugin to keep editing. |
| `src/main/resources/assets/age_of_dragons/geo/entity/dragon_tier_N.geo.json` | Models the game loads |
| `src/main/resources/assets/age_of_dragons/animations/entity/dragon.animation.json` | `idle`, `walk`, `fly`, `hover`, `breath`, `bite`, `roar`, shared by every tier |
| `src/main/java/.../entity/DragonTailMotion.java` | The tail is animated in code, not keyframed, so it never loops: a wave travels down it, mixed with a slower wave that never lines up with the first. Its speed and amplitude blend smoothly between standing, walking and flying. It swings out when the dragon turns and trails behind when it climbs or dives. (In Blockbench the tail stays still.) |
| `src/main/resources/assets/age_of_dragons/textures/entity/dragon/tier_N.png` (+ `_glowmask`) | Texture per tier, and what glows |
| `blockbench/previews/` | Blockbench renders of every tier: 3/4, side, top, head, and animation poses |

The models are generated by `tools/model/build_dragon.py` (shapes, textures, glow masks, animations).
`tools/blockbench/build_bbmodel.mjs` then loads each tier into Blockbench (web version, headless) with the official
GeckoLib plugin, saves the `.bbmodel` projects, re-exports the geo/animation JSON through Blockbench's GeckoLib
exporter, and renders the previews:

```bash
python3 tools/model/build_dragon.py
node tools/blockbench/build_bbmodel.mjs
```

If you edit a model in Blockbench by hand, export from Blockbench (*File → Export → Export GeckoLib Model* and
*Export Animations*) over the files above and stop using the generator scripts, or they will overwrite your changes.
Keep the bone names the animations use (`body`, `neck1`, `neck2`, `skull`, `jaw`, `tail1`–`tail4`, `wing_left`,
`wing_left_tip`, the `*_leg` / `*_leg_lower` bones and their right-side twins). `head` is turned in code toward where
the dragon looks (keep it without rotation; pose the head through `skull`), and the fire stream comes out of the empty
`mouth` bone at the tip of the snout. In Blockbench the models look twice as big as they do in game, because the
renderer draws them at half size.

## Building and testing

```bash
./gradlew build
```

```bash
./gradlew runGameTestServer
```

```bash
./gradlew runClient
```

`./gradlew runClient -PquickPlayWorld=<save name>` loads straight into a singleplayer world. The GameTests check that
every tier gets its stats and is strictly bigger and stronger than the tier below. They also check the 2000-health tier
5, `/summon` with `{Tier:n}`, the tier spawn eggs, growing up, kills feeding growth, fire breath burning only what
the head points at (not the dragon's target off to the side), dragons tilting their heads down at prey below them,
the flame front travelling out, the roar (and never roaring mid-breath), and that the tail motion never jumps.

## Code map

- `entity/DragonTier.java`: default stats per tier
- `Config.java`: config file (per-tier stats, spawning, growth, breath)
- `registry/ModSounds.java`: the dragon roar sound event
- `entity/DragonEntity.java`: the dragon (tiers, growth, roaring, flight physics, save data, GeckoLib controllers)
- `entity/DragonFireBreath.java`: fire breath timing, damage cone and travelling flame front, block fires
- `entity/DragonFlameStream.java`: the flames of a breath (client side): where each one is, how big, how long it lives
- `entity/DragonTailMotion.java`: procedural tail animation (no loop)
- `entity/ai/`: flight steering (`DragonMoveControl`), head aiming from the mouth (`DragonLookControl`) and goals
  (take off, land, air attack with hover-and-breathe, wander, melee + breath)
- `client/`: GeckoLib model (model and texture per tier; keeps the snout on the look direction while breathing),
  renderer (half-size drawing, glow layer) and
  the fire: `DragonMouthLayer` records where the `mouth` bone is, `DragonFlameRenderer` draws the stream
- `gametest/DragonGameTests.java`: automated in-game tests
