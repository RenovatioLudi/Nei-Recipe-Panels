# NEI Recipe Panels

A client-and-server quality of life mod ported from [GTNewHorizons/Nei-Recipe-Panels](https://github.com/GTNewHorizons/Nei-Recipe-Panels) (tag `1.0.3`) to Minecraft 1.20.1 (Forge, Fabric) and 1.21.1, 26.1.2, 26.2, 26.3 and 26.4 (NeoForge, Fabric). Not affiliated with the GTNH team. Work in progress: it builds on all six versions but has not been run in a game yet.

## Usage
1. Craft a **Recipe Blueprint** (2 paper and 1 redstone, shapeless).
2. In NEI Rewrite's recipe screen, click the Panel button on a recipe. One blueprint turns into a **Recipe Panel** holding that recipe and the ingredient alternatives shown.
3. Right-click a wall, floor or ceiling to hang the panel. Right-click it to reopen the recipe in NEI. Sneak and right-click to set a name or hide the background.
4. Hover an imprinted panel in any inventory and press NEI's recipe or usage key to open its recipe or its result's uses. Hold Shift to see the result's icon.

## Config
`config/neirecipepanels.properties`: `recipe.registerBlueprintRecipe`, `server.panelMode` (`DISABLED`, `CREATIVE_ONLY`, `OP_ONLY`, `EVERYONE`), `server.consumeInCreative`, `server.maxIngredients`, `server.maxSnapshotBytes`, `client.textureBudgetMB`, `client.supersample`, `client.buttonRequiresBlueprint`. Defaults match GTNH. The two texture options are kept for parity and do nothing.

## Known differences from GTNH
The main one: GTNH draws NEI's own recipe layout onto the panel, and NEI Rewrite has no call for that, so this port draws its own slots, arrow and counts.

## Building
`tools/build.sh all` builds every version into `dist/dev/`.

License: LGPL-3.0-or-later.
