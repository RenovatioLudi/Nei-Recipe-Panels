# NEI Recipe Panels

[![CurseForge downloads](https://cf.way2muchnoise.eu/1891202.svg)](https://www.curseforge.com/minecraft/mc-mods/nei-recipe-panels-modern)

A client-and-server quality of life mod ported from [GTNewHorizons/Nei-Recipe-Panels](https://github.com/GTNewHorizons/Nei-Recipe-Panels) (tag `1.0.3`) to Minecraft 1.20.1 (Forge, Fabric) and 1.21.1, 26.1.2, 26.2, 26.3 and 26.4 (NeoForge, Fabric). Not affiliated with the GTNH team.

## Usage
1. Craft a **Recipe Blueprint** (2 paper and 1 redstone, shapeless).
2. In NEI Rewrite's recipe screen, click the Panel button on a recipe. One blueprint turns into a **Recipe Panel** holding that recipe and the ingredient alternatives shown.
3. Right-click a wall, floor or ceiling to hang the panel. Right-click it to reopen the recipe in NEI. Sneak and right-click to set a name or hide the background.
4. Hover an imprinted panel in any inventory and press NEI's recipe or usage key to open its recipe or its result's uses.
5. With [Jade](https://modrinth.com/mod/jade) installed, look at an item on a hung panel to see what it is.

## Config
`config/neirecipepanels.properties`: `recipe.registerBlueprintRecipe`, `server.panelMode` (`DISABLED`, `CREATIVE_ONLY`, `OP_ONLY`, `EVERYONE`), `server.consumeInCreative`, `server.maxIngredients`, `server.maxSnapshotBytes`, `client.textureBudgetMB`, `client.supersample`, `client.buttonRequiresBlueprint`. Defaults match the original's. `client.supersample` sets how sharp the panel picture is and `client.textureBudgetMB` how much memory the pictures may use.

## NEI Rewrite
NEI Rewrite is optional. If you install it, use 1.5.0 or newer: the game refuses to start with an older one.

## Tested
0.1.1, on all twelve version and loader pairs with a development build of NEI Rewrite 1.5.0 and with Jade: the picture on a hung panel, its Jade line, opening its recipe and closing back to the game, the settings screen, reloading resources and breaking it in survival.

0.1.0, on all twelve pairs: imprinting with the Panel button, hanging panels on every face, item animation, the Shift icon, the recipe and usage keys over a panel item, and water next to a panel. Screenshots of a hung panel matched the original's at GUI scales 2 and 3.

## Known differences from Nei-Recipe-Panels
- Without NEI Rewrite, a panel shows a simpler layout of slots, arrow and counts drawn by this mod.
- Right-clicking a hung panel opens its recipe with alternatives cycling, where the original keeps the ones shown on the panel. NEI Rewrite cannot open a recipe with fixed choices yet.
- There is no settings screen in the mod list; edit the config file.
- Where NEI Rewrite cannot tell two recipes apart, the panel shows the first one without saying so, where the original says that several match.
- The server does not limit how fast a player can ask it to make or change panels, where the original does.

## Building
`tools/build.sh all` builds every version into `dist/dev/`.

License: MIT.
