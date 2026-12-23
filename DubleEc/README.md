# DubleEc

Paper 1.21.11 plugin: every ender chest has 54 slots instead of 27.

Download: [DubleEc-1.0.1.jar](DubleEc-1.0.1.jar). Put it in the server's `plugins/` folder and restart, or run `/plugman load DubleEc-1.0.1`.

## Commands (ops only, perm `dubleec.command`)
- `/ec` - open your own ender chest
- `/ec <player>` - open someone else's, online or offline, to take items out or put items in

These replace `/ec`, `/enderchest` and `/echest` from other plugins.

## Good to know
- Items already in a player's normal ender chest are moved over when they join, or when an op opens that chest.
- Chests are saved in `plugins/DubleEc/chests/`. Back that folder up with the world.
- Removing the plugin gives everyone back an empty normal ender chest; the items stay in that folder.

## Build
`mvn package` in this folder (Java 21) - jar ends up in `target/`.
