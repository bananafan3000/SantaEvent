# Railgun

Paper 1.21.11 plugin: a bow and a crossbow that fire one sonic boom blast of 30 arrows and then break.

Download: [Railgun-1.1.0.jar](Railgun-1.1.0.jar). Put it in the server's `plugins/` folder and restart, or run `/plugman load Railgun-1.1.0`.

## Command (ops only, perm `railgun.command`)
- `/railgun <bow|crossbow> [amount]` - get 1 to 64 railguns. What doesn't fit in your inventory drops at your feet.

Anyone can shoot one. The crossbow comes loaded; the bow uses one of your own arrows per shot.

Railguns always have Curse of Vanishing, so they disappear when the player holding them dies.

## What a hit on a player does
- **No shield:** pops a totem and takes 40% durability off each armor piece.
- **Shield up, facing the arrow:** breaks the shield, pops a totem and takes 20% durability off each armor piece.
- **No totem:** they die.

One shot counts once per player, however many of its arrows land.

It breaks after one shot, even on a miss. Creative players, and places where PvP is off, are not affected. Mobs take normal arrow hits. The arrows can't be picked up and disappear 5 seconds after landing.

## Build
`mvn package` in this folder (Java 21) - jar ends up in `target/`.
