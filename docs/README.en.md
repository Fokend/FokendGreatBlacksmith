[Русский](../README.md) | **English** | [Қазақша](README.kk.md) | [Español](README.es.md)

# FokendGreatBlacksmith

![Paper 1.21.11](https://img.shields.io/badge/Paper-1.21.11-blue)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![All Rights Reserved](https://img.shields.io/badge/License-All%20Rights%20Reserved-red)

An event-driven arena dungeon and progression plugin for **Paper 1.21.11** (Java 21). Combines an automated Great Blacksmith event cycle, terrain rollback, scaling mob waves, the **Zhitak** reward merchant, PDC-tagged custom gear, and an uncapped anvil upgrade pipeline.

---

## Event Lifecycle

The dungeon runs on an automated schedule or admin trigger via an explicit state machine:

```text
[IDLE / WAITING]
       │ (player enters trigger radius / admin spawn)
       ▼
  [COUNTDOWN]  ─── countdown titles + sound cues
       │
       ▼
    [WAVES]    ─── scaling mob waves (HP & damage)
       │
   ┌───┴────────────────────────┐
   ▼                            ▼
[REWARD]                     [FAILED]
Extraction window            Cleanup timer
Zhitak merchant active       No reward drops
   │                            │
   └───────────┬────────────────┘
               ▼
           [ROLLBACK]
Restores original blocks and clears stray mobs
```

During active states (`COUNTDOWN`, `WAVES`, `REWARD`), non-admin block changes, explosions, fire spread, and liquid flow inside the arena bounds are intercepted, and original block states are restored on rollback.

---

## Custom Items

All items are tagged via `PersistentDataContainer` (PDC) so vanilla mechanics remain unaffected:

| Item ID | Base Material | Overview |
|---|---|---|
| `forge_warhammer` | `NETHERITE_AXE` | Forge Warhammer: heavy hits; critical strikes unleash an AoE seismic shockwave. |
| `vulcan_shield` | `SHIELD` | Vulcan Shield: blocking builds heat stacks; releasing at max stacks blasts and ignites attackers. |
| `slag_crossbow` | `CROSSBOW` | Slag Crossbow: fires explosive slag bolts that leave a molten puddle. |
| `blacksmith_blade` | `NETHERITE_SWORD` | Blacksmith Blade: bonus damage against armored foes and fire protection. |
| `blacksmith_helmet` / `chestplate` / `boots` | Netherite Armor | Blacksmith Armor: magma/lava immunity and dungeon combat bonuses. |
| `slag_grapple` | `FISHING_ROD` | Slag Grapple: hooks terrain to pull the user or drags hooked mobs closer. |
| `anvil_totem` | `TOTEM_OF_UNDYING` | Anvil Totem: rescues from lethal hits and drops an anvil onto the attacker. |
| `mace_stick` | `STICK` | Mace Stick: lightweight blunt weapon with heavy knockback. |
| `spawner_boat` | `OAK_BOAT` | Spawner Boat: utility vessel for relocating spawners. |
| `titan_draught` | `POTION` | Titan Draught: grants Resistance II, Strength II, and Slowness I. |
| `slag_potion` | `SPLASH_POTION` | Slag Potion: spawns a lingering molten pool dealing fire damage over time. |

---

## Uncapped Anvil & Upgrade Cores

The plugin extends anvil combinations so enchantments can be raised above vanilla maximum levels using cores:

- **`cb_orange`** — Orange Core (fire & blast enchantments).
- **`cb_purple`** — Purple Core (utility enchantments: Fortune, Looting, Unbreaking, Efficiency).
- **`cb_green`** — Green Core (defensive enchantments).
- **`cb_master`** — Master Core (universal catalyst, bypasses the *"Too Expensive!"* limit).

---

## Merchant NPC: Zhitak

When waves are cleared, **Zhitak** spawns at the center of the arena:
- Trades dungeon drops for custom books, upgrade cores, and forged gear.
- Despawns automatically when the reward window ends.

---

## Requirements & Installation

- **Platform:** Paper `1.21.11` (`api-version: 1.21`)
- **Java:** 21
- **Release JAR:** [GitHub Releases](https://github.com/Fokend/FokendGreatBlacksmith/releases/latest)

1. Copy the JAR from [Releases](https://github.com/Fokend/FokendGreatBlacksmith/releases/latest) into your server's `plugins/` folder.
2. Restart the server and verify with `/blacksmith status`.

---

## Commands & Permissions

Aliases: `/greatblacksmith`, `/kuznec`.

| Command | Permission | Description |
|---|---|---|
| `/blacksmith status` | `greatblacksmith.admin` | Show current dungeon state and timer |
| `/blacksmith spawn` / `here` | `greatblacksmith.admin` | Force a dungeon spawn (random or at player location) |
| `/blacksmith stop` | `greatblacksmith.admin` | Stop the active event and trigger rollback |
| `/blacksmith shop` / `shopcheck` | `greatblacksmith.admin` | Open or inspect Zhitak's trade inventory |
| `/blacksmith givecore <cb_orange\|cb_purple\|cb_green\|cb_master>` | `greatblacksmith.admin` | Give an upgrade core |
| `/blacksmith giveitem <item_id>` | `greatblacksmith.admin` | Give a custom dungeon item |
| `/blacksmith givebook <enchant> <level>` | `greatblacksmith.admin` | Give an uncapped enchanted book |

---

## Building from Source

```bash
./gradlew clean build
```

The output JAR is created in `build/libs/`.

---

## License & Credits

© 2026 **Fokend**. [All Rights Reserved](../LICENSE).  
Use, copying, modification and distribution require written permission from the author. Distribution under another name will lead to legal action.  
Author: **Fokend** · Concept: **SpIIdraNer**.
