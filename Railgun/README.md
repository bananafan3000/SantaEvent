# Railgun

Paper 1.21.11 plugin: a bow and a crossbow that fire one sonic boom arrow and then break.

Download: [Railgun-1.0.0.jar](Railgun-1.0.0.jar). Put it in the server's `plugins/` folder and restart, or run `/plugman load Railgun-1.0.0`.

## Command (ops only, perm `railgun.command`)
- `/railgun <bow|crossbow> [amount]` - get 1 to 64 railguns. What doesn't fit in your inventory drops at your feet.

Anyone can shoot one. The crossbow comes loaded; the bow uses your own arrows.

## What a hit on a player does
- **No shield:** pops a totem and takes 25% durability off each armor piece.
- **Shield up, facing the arrow:** breaks the shield and still pops a totem. Armor is not worn.
- **No totem:** they die.

It breaks after one shot, even on a miss. Creative players, and places where PvP is off, are not affected. Mobs take a normal arrow hit.

## Build
`mvn package` in this folder (Java 21) - jar ends up in `target/`.
