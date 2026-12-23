# SantaEvent

Paper 1.21.11 plugin: Santa flies over spawn on his sled with reindeer and drops presents players can claim.

## Commands
- `/santa` - start the event (perm `santa.admin`)
- `/santa stop` - stop it
- `/santa presentloot` - edit the loot chest for presents

## Build
`mvn package` (Java 21) - jar ends up in `target/`.

## Resource pack
`resourcepack/` holds the ho-ho-ho sound and Santa skin. Zip its contents and host it, then set `resource-pack` + `resource-pack-sha1` in `server.properties`.

## Other plugins in this repo
- [DubleEc](DubleEc/) - double-size ender chests, plus `/ec` for ops
