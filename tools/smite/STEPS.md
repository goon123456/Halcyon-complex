# Fewer Halcyon facilities above ground: what to install and type

Two files, both for the server only. Players need nothing new.

- `halcyon-fewer-facilities.zip`: a datapack. Land that is made from now on gets the big buildings about 3,000 blocks apart (1,500 at the least). It stays in for good.
- `halcyon-smite.jar` (inside `halcyon-smite.zip`): a temporary mod. It finds the buildings that are already in the world and removes the ones that are too many. Take it out again afterwards.

## Steps
1. **Back up the world first.** A removed building cannot be brought back.
2. Put `halcyon-fewer-facilities.zip` as it is into `world/datapacks/` and `halcyon-smite.jar` into `mods/`. Restart the server.
3. In the console type `smite scan` (in game, as an operator: `/smite scan`). This only reads. It looks through the whole overworld, also where nobody is. A number after it sets another distance, for example `smite scan 2000`; `smite scan 0` keeps only the ones in use.
4. Read `config/halcyon-smite/list.txt`. Every building is there with its place and KEEP or REMOVE. `smite keep 12`, `smite remove 12`, `smite remove all` and `smite keep all` change that.
5. `smite go` removes what is marked REMOVE, one chunk a tick, about 6 seconds a building. `smite stop` halts it, `smite status` says how far it is. A building with a player within about 150 blocks is left out; type `smite go` again later for those.
6. When it says Done: `save-all`. At the next restart take `halcyon-smite.jar` out of `mods/`. Leave the datapack in.

## What it keeps by itself
- Buildings whose elevator somebody has ridden.
- Buildings where players were about for a minute or more and where there are chests or blocks that Halcyon did not put there. These are listed with what was found.
- Of the rest, going outward from the world spawn, each one that is at least the asked distance from all that stay.
`smite remove N` overrules this for one building. For one that is in use it warns: what players left there goes, and whoever is below it later comes up into an open field. It does not run while anybody is in the Annex below.

## What it leaves behind
Flat ground at the height the building stood on, with the soil, grass, flowers and trees of that land, and snow where there was snow. A strip of up to 15 blocks along the edge gets grass only. Deeper than 4 blocks under the old floor nothing is changed.

## Good to know
- Nothing happens at the start of the server or by itself. If the server stops halfway, `smite go` after the restart goes on; doing a building twice does no harm.
- Small ruins whose track pointed at a removed building now lead to an empty field.
- Saved elevators keep their numbers. A removed building's elevator stays in Halcyon's list, marked as no longer a building, so no creatures are kept there.
- Only the overworld is looked at.
- Tried on test worlds with Halcyon's server jars of 1 and 2 January and beside the OppenCraft v2.C server mods, three buildings at a time. Not tried: the live world, hundreds in one run, many players online.
- Separate from this and also without it: in tests the server sometimes hung while stopping when a player had been teleported into new land seconds before. If a stop ever takes minutes, that is the likely cause.
