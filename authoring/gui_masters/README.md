# Good Content GUI illustration masters

`raw/` contains original image generations composed for this GUI. `crops.json` maps each of the 37 menu sketches, 17 replacement loading illustrations and 7 card portraits to a source sheet and an `[x, y, width, height]` rectangle in pixels. For the two redrawn Threads scenes the map uses the replacement, not the cell on the earlier sheet. The approved water illustration has its own source at `../lessons/water.png`.

Run `python3 authoring/prepare_art.py --gui-only` from the mod root to crop and size the GUI textures, including card thumbnails. `python3 authoring/prepare_art.py --check` recalculates the derivatives and compares them to the shipped PNGs. The original card masters in `../masters/` are still the item-art inputs; they are not GUI inputs.
