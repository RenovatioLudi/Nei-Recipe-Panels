# Changelog

## 0.1.1
Closer to GTNH:
- With Jade installed, looking at an item on a hung panel shows that item.
- The usage key over a panel whose result has no uses does nothing instead of printing a message.
- A broken panel drops from the middle of the block, even with the `doTileDrops` game rule off.
- Axes break panels faster.
- Panels no longer hang on glass, ice or other see-through blocks. One already hung there drops when that block changes.
- A panel with a hidden background stays hidden when its recipe is gone.
- The loading and failure notices no longer show the panel's name.
- A panel whose recipe now matches more than one says so.
- An unbound NEI recipe or usage key no longer acts as R or U over a panel item.
- The settings screen dims the world without blurring it.
- `recipe.registerBlueprintRecipe=false` removes both crafting recipes.
- `client.textureBudgetMB` limits the memory panel pictures use.
- Panel pictures are redrawn after a resource pack or language change and in another dimension.
- Panels appear faster when many come into view.

## 0.1.0
- First version.
- Recipe panels use NEI Rewrite 1.5.0 or newer.
