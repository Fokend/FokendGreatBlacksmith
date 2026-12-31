[Русский](../README.md) | [English](README.en.md) | [Қазақша](README.kk.md) | **Español**

# FokendGreatBlacksmith

![Paper 1.21.11](https://img.shields.io/badge/Paper-1.21.11-blue)
![Java 21](https://img.shields.io/badge/Java-21-orange)
![All Rights Reserved](https://img.shields.io/badge/License-All%20Rights%20Reserved-red)

Plugin de mazmorra y progresión orientado a eventos para **Paper 1.21.11** (Java 21). Combina un ciclo automático de arena del Gran Herrero, restauración del terreno (rollback), oleadas escalables de mobs, el mercader **Zhitak**, equipo personalizado con PDC y un sistema de yunque sin límite de nivel de encantamientos.

---

## Ciclo de vida del evento

La mazmorra se ejecuta de forma automática o mediante comando de administrador a través de una máquina de estados:

```text
[IDLE / ESPERA]
       │ (jugador entra en el radio / aparición manual)
       ▼
  [COUNTDOWN]  ─── cuenta regresiva y señales de sonido
       │
       ▼
    [WAVES]    ─── oleadas con vida y daño escalables
       │
   ┌───┴────────────────────────┐
   ▼                            ▼
[REWARD]                     [FAILED]
Ventana de recompensas       Temporizador de limpieza
Mercader Zhitak activo       Sin recompensas
   │                            │
   └───────────┬────────────────┘
               ▼
           [ROLLBACK]
Restaura bloques originales y limpia mobs
```

Durante las fases activas (`COUNTDOWN`, `WAVES`, `REWARD`), se bloquean cambios de bloques por jugadores, explosiones y propagación de fuego o líquidos en la arena; al finalizar, el terreno original se restaura automáticamente.

---

## Objetos personalizados

Todos los objetos se identifican mediante `PersistentDataContainer` (PDC) para evitar conflictos con las mecánicas vanilla:

| ID del objeto | Material base | Descripción |
|---|---|---|
| `forge_warhammer` | `NETHERITE_AXE` | Martillo de la Forja: alto daño; los golpes críticos desatan una onda sísmica en área. |
| `vulcan_shield` | `SHIELD` | Escudo de Vulcano: bloquear acumula cargas de calor; al máximo provoca una explosión ígnea. |
| `slag_crossbow` | `CROSSBOW` | Ballesta de Escoria: dispara proyectiles explosivos que dejan un charco ardiente. |
| `blacksmith_blade` | `NETHERITE_SWORD` | Espada del Herrero: daño extra contra objetivos con armadura y protección contra el fuego. |
| `blacksmith_helmet` / `chestplate` / `boots` | Armadura de netherita | Armadura del Herrero: protección contra lava/magma y bonificaciones dentro de la mazmorra. |
| `slag_grapple` | `FISHING_ROD` | Gancho de Escoria: impulsa al jugador hacia el terreno o atrae mobs enganchados. |
| `anvil_totem` | `TOTEM_OF_UNDYING` | Tótem del Yunque: salva de un golpe letal y deja caer un yunque sobre el atacante. |
| `mace_stick` | `STICK` | Bastón Maza: arma ligera con gran empuje. |
| `spawner_boat` | `OAK_BOAT` | Bote de Spawner: objeto utilitario para reubicar spawners. |
| `titan_draught` | `POTION` | Brebaje del Titán: otorga Resistencia II, Fuerza II y Lentitud I. |
| `slag_potion` | `SPLASH_POTION` | Poción de Escoria: crea una zona de magma persistente con daño continuo de fuego. |

---

## Yunque sin límite y núcleos

El plugin amplía las combinaciones del yunque para subir encantamientos por encima del límite vanilla usando núcleos:

- **`cb_orange`** — Núcleo Naranja (encantamientos de fuego y explosión).
- **`cb_purple`** — Núcleo Púrpura (encantamientos de utilidad: Fortuna, Saqueo, Irrompibilidad, Eficiencia).
- **`cb_green`** — Núcleo Verde (encantamientos defensivos).
- **`cb_master`** — Núcleo Maestro (catalizador universal que ignora el límite *"¡Demasiado caro!"*).

---

## Mercader Zhitak

Al superar las oleadas, **Zhitak** aparece en el centro de la arena:
- Intercambia botín de la mazmorra por libros especiales, núcleos y equipo forjado.
- Desaparece automáticamente al concluir el tiempo de recompensa.

---

## Requisitos e instalación

- **Plataforma:** Paper `1.21.11` (`api-version: 1.21`)
- **Java:** 21
- **Versión compilada:** [GitHub Releases](https://github.com/Fokend/FokendGreatBlacksmith/releases/latest)

1. Copia el `.jar` desde [Releases](https://github.com/Fokend/FokendGreatBlacksmith/releases/latest) a la carpeta `plugins/` del servidor.
2. Reinicia el servidor y comprueba el estado con `/blacksmith status`.

---

## Comandos y permisos

Alias: `/greatblacksmith`, `/kuznec`.

| Comando | Permiso | Descripción |
|---|---|---|
| `/blacksmith status` | `greatblacksmith.admin` | Muestra el estado actual de la mazmorra y el temporizador |
| `/blacksmith spawn` / `here` | `greatblacksmith.admin` | Fuerza la aparición de la mazmorra (aleatoria o en tu posición) |
| `/blacksmith stop` | `greatblacksmith.admin` | Detiene el evento activo e inicia el rollback |
| `/blacksmith shop` / `shopcheck` | `greatblacksmith.admin` | Abre o inspecciona la tienda de Zhitak |
| `/blacksmith givecore <cb_orange\|cb_purple\|cb_green\|cb_master>` | `greatblacksmith.admin` | Entrega un núcleo de mejora |
| `/blacksmith giveitem <item_id>` | `greatblacksmith.admin` | Entrega un objeto personalizado de la mazmorra |
| `/blacksmith givebook <enchant> <level>` | `greatblacksmith.admin` | Genera un libro con encantamientos sin límite |

---

## Compilación desde el código fuente

```bash
./gradlew clean build
```

El archivo `.jar` compilado se genera en `build/libs/`.

---

## Licencia y créditos

© 2026 **Fokend**. [Todos los derechos reservados](../LICENSE).  
El uso, la copia, la modificación y la distribución requieren permiso escrito del autor. La distribución con otro nombre dará lugar a acciones legales.  
Autor: **Fokend** · Idea: **SpIIdraNer**.
