# Oddsquad: Nyx & Rhett (Fabric, Minecraft 26.3)

UNTESTED: this source has not yet been compiled against Minecraft or played.

## Build
Install JDK 25, then run `./gradlew build` (Windows: `gradlew.bat build`).
Put `build/libs/oddsquad-0.1.0.jar` and Fabric API in your `mods` folder.

## Play
Right-click an item to transform, right-click it again to change back. Double-tap jump to fly.
Items are in the Tools creative tab, or `/give @s oddsquad:halo_compass`, `oddsquad:kiln_core`, `oddsquad:sir_slurpsalot`.
Keys can be changed in Controls.

| Key | Nyx (psychic) | Rhett (cyborg) |
|---|---|---|
| Z | Grab a mob or block, press again to throw | Plasma Lance beam |
| X | Shockwave | Piston Fist (rocket punch) |
| C | Barrier | Jet Dash |
| V | Updraft and slam | Anvil Drop ground slam |
| B | Puppet: mobs attack each other | Overdrive |
| G | Pocket Galaxy (ultimate) | Furnace Heart (ultimate) |

## Sir Slurpsalot
Hit a creature to taste its talent (lasts 30 s), right-click to use it.
Chicken: float and high jumps. Creeper: a polite kaboom. Enderman: blink.
Spider: everyone gets sticky. Anything else: soup.

## Settings
`config/oddsquad.properties` has `terrainDestruction=true`. Set false and restart to protect builds.

## Known quirks
Worn armor and held items still show. Mobs notice transformed heroes from a shorter range.
Knockback can still push players when PvP is off.
