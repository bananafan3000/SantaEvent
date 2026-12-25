# Railgun

Paper 1.21.11 plugin: a bow and a crossbow that fire one sonic boom arrow and then break.

Download: [Railgun-1.2.1.jar](Railgun-1.2.1.jar). Put it in the server's `plugins/` folder and restart, or run `/plugman load Railgun-1.2.1`.

## Command (ops only, perm `railgun.command`)
- `/railgun <bow|crossbow> [amount]` - get 1 to 64 railguns. What doesn't fit in your inventory drops at your feet.

Anyone can shoot one. The crossbow comes loaded; the bow uses one of your own arrows.

Railguns always have Curse of Vanishing, so they disappear when the player holding them dies.

## What a hit on a player does
- **No shield:** pops a totem and takes 40% durability off each armor piece.
- **Shield up, facing the arrow:** breaks the shield, pops a totem and takes 20% durability off each armor piece.
- **No totem:** they die.

It breaks after one shot, even on a miss. Creative players, and places where PvP is off, are not affected. Mobs take a normal arrow hit. The arrow can't be picked up and disappears 5 seconds after landing.

If something else on the server blocks the damage (PvP off, same team, a protected area or another plugin), the shooter sees a message above the hotbar.

## Build
`mvn package` in this folder (Java 21) - jar ends up in `target/`.
