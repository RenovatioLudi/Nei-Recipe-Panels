# NEI Recipe Panels

A client-and-server quality of life mod ported from [GTNewHorizons/Nei-Recipe-Panels](https://github.com/GTNewHorizons/Nei-Recipe-Panels) (tag `1.0.3`) to Minecraft 1.20.1 (Forge, Fabric) and 1.21.1, 26.1.2, 26.2, 26.3 and 26.4 (NeoForge, Fabric). Not affiliated with the GTNH team. It is still a work in progress.

## Usage
1. Craft a **Recipe Blueprint** (2 paper and 1 redstone, shapeless).
2. In NEI Rewrite's recipe screen, click the Panel button on a recipe. One blueprint turns into a **Recipe Panel** holding that recipe and the ingredient alternatives shown.
3. Right-click a wall, floor or ceiling to hang the panel. Right-click it to reopen the recipe in NEI. Sneak and right-click to set a name or hide the background.
4. Hover an imprinted panel in any inventory and press NEI's recipe or usage key to open its recipe or its result's uses.

## Config
`config/neirecipepanels.properties`: `recipe.registerBlueprintRecipe`, `server.panelMode` (`DISABLED`, `CREATIVE_ONLY`, `OP_ONLY`, `EVERYONE`), `server.consumeInCreative`, `server.maxIngredients`, `server.maxSnapshotBytes`, `client.textureBudgetMB`, `client.supersample`, `client.buttonRequiresBlueprint`. Defaults match GTNH. `client.supersample` sets how sharp the panel picture is; `client.textureBudgetMB` is kept for parity and does nothing.

## Tested
The in-game test script (imprinting with the Panel button, hanging panels on every face, the settings screen, breaking, item animation, the Shift icon) passes with NEI Rewrite on 1.20.1, 1.21.1, 26.1.2, 26.2, 26.3 and 26.4, on both loaders of each. 26.4 needs a NEI Rewrite build that can open recipes there.

## Known differences from GTNH
- Panels are drawn with NEI Rewrite's recipe drawing, placed by GTNH's layout rule. NEI Rewrite puts the slots about 15 pixels left of where GTNH's NEI does and draws no box behind them, so on a panel the recipe sits left of centre until NEI Rewrite changes. Without NEI Rewrite, a panel shows a simpler layout of slots, arrow and counts drawn by this mod.
- With nine or more animating panels within 3 blocks, the game dropped from 60 to 30 fps on 26.2 in testing. 1.21.1 did not.

## Building
`tools/build.sh all` builds every version into `dist/dev/`.

License: MIT.
