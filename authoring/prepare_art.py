#!/usr/bin/env python3
"""Prepare GUI textures from dedicated illustration masters, separately from item art."""
import argparse
import json
import subprocess
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument('review_bundle', type=Path, nargs='?', help='optional original item-card master bundle')
parser.add_argument('--check', action='store_true', help='check derivatives without modifying any files')
parser.add_argument('--gui-only', action='store_true', help='leave item sprites and models alone')
args = parser.parse_args()
authoring = Path(__file__).resolve().parent
assets = authoring.parent / 'src/main/resources/assets/better_discovery_guides'
gui = assets / 'textures/gui'
masters = authoring / 'gui_masters'
cards = json.loads((authoring / 'discoveries.json').read_text())['cards']
briefs = json.loads((assets / 'loading_briefs/catalogue.json').read_text())['briefs']
illustrations = json.loads((masters / 'crops.json').read_text())
menu_ids = sorted(Path(k).name for k in illustrations if k.startswith('menu_sketches/'))


def prepare(source, target, *options):
    image = subprocess.check_output(['gm', 'convert', str(source), *options, '-strip', 'png:-'])
    if target.is_file() and target.read_bytes() == image:
        return
    if args.check:
        raise ValueError(f'{target} is missing or does not match {source}')
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(image)


def check_masters(group, ids):
    actual = {k.split('/')[1] for k in illustrations if k.startswith(group + '/')}
    if actual != set(ids):
        raise ValueError(f'{group}: missing {set(ids) - actual}; unexpected {actual - set(ids)}')


def prepare_crop(rel, *options, target=None):
    crop = illustrations[rel.with_suffix('').as_posix()]
    x, y, w, h = crop['crop']
    prepare(masters / crop['sheet'], target or gui / rel, '-crop', f'{w}x{h}+{x}+{y}', '+repage', *options)


# Preflight the entire set before overwriting any runtime illustration. Never use
# the old lesson/card art, or an existing runtime texture, as a GUI input.
for crop in illustrations.values():
    if not (masters / crop['sheet']).is_file():
        raise FileNotFoundError(crop['sheet'])
missing = {p.stem for p in (gui / 'menu_sketches').glob('*.png')} - set(menu_ids)
if missing:
    raise ValueError(f'Menu textures without illustrated sources: {missing}')
check_masters('threads', [c['id'] for c in cards])
check_masters('loading_briefs', [b['id'] for b in briefs if b['id'] != 'water'])
for name in menu_ids:
    rel = Path('menu_sketches') / (name + '.png')
    prepare_crop(rel, '-resize', '512x342!')
for brief in briefs:
    rel = Path('loading_briefs') / (brief['id'] + '.png')
    if brief['id'] == 'water':
        prepare(authoring / 'lessons/water.png', gui / rel, '-resize', '512x256!')
    else:
        prepare_crop(rel, '-resize', '512x256!')
for card in cards:
    name = card['id']
    rel = Path('threads') / (name + '.png')
    prepare_crop(rel, '-resize', '256x384!')
    prepare_crop(rel, '-resize', '64x96!', '-sharpen', '0x0.6', '-filter', 'point',
                 '-resize', '256x384!', target=gui / rel.with_name(name + '_thumb.png'))
    if not args.gui_only:
        source = authoring / 'masters' / (name + '.png')
        if args.review_bundle and (args.review_bundle / 'masters' / source.name).is_file():
            source = args.review_bundle / 'masters' / source.name
        prepare(source, assets / 'textures/item/thread_cards' / source.name, '-resize', '256x384!')
        layer = 'better_discovery_guides:item/thread_cards/' + name
        model = {'parent': 'minecraft:item/generated', 'textures': {'layer0': layer}}
        if not args.check:
            (assets / 'models/item/thread_cards' / (name + '.json')).write_text(json.dumps(model, indent=2) + '\n')
if not args.gui_only and not args.check:
    model = {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'minecraft:item/paper', 'particle': 'minecraft:item/paper'},
             'overrides': [{'predicate': {'better_discovery_guides:thread_index': c['order']},
                            'model': 'better_discovery_guides:item/thread_cards/' + c['id']} for c in cards]}
    (assets / 'models/item/thread_facsimile.json').write_text(json.dumps(model, indent=2) + '\n')
print(f'{"Checked" if args.check else "Prepared"} {len(menu_ids)} menu sketches, {len(briefs)} lessons, '
      f'{len(cards)} card portraits and {len(cards)} thumbnails.')
