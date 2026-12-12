#!/usr/bin/env python3
"""Build original item art and dark, etched GUI derivatives from reviewed art."""
import argparse
import json
import struct
import subprocess
import zlib
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument('review_bundle', type=Path, nargs='?', help='optional active-task review input')
parser.add_argument('--check', action='store_true', help='validate inputs and prepared GUI art')
parser.add_argument('--gui-only', action='store_true', help='prepare GUI art without writing item art or models')
args = parser.parse_args()
repo = Path(__file__).resolve().parent.parent
assets = repo / 'src/main/resources/assets/better_discovery_guides'
gui = assets / 'textures/gui'
cards = json.loads((repo / 'authoring/discoveries.json').read_text())['cards']
briefs = json.loads((assets / 'loading_briefs/catalogue.json').read_text())['briefs']

# Menus have no separate masters. Mark a treated PNG so later runs retain it.
ART_CHUNK = b'bdGt'  # private ancillary PNG chunk
ART_VERSION = b'night-journal-1'
PINE = (13, 21, 19)
MINT = (233, 244, 235)


def png_chunks(data):
    if data[:8] != b'\x89PNG\r\n\x1a\n':
        raise ValueError('Expected PNG image')
    offset = 8
    while offset < len(data):
        length = struct.unpack_from('>I', data, offset)[0]
        kind = data[offset + 4:offset + 8]
        end = offset + 12 + length
        if end > len(data):
            raise ValueError('Truncated PNG image')
        yield kind, data[offset + 8:offset + 8 + length], offset
        offset = end
        if kind == b'IEND':
            break


def dimensions(data):
    return struct.unpack_from('>II', data, 16)


def treated(data):
    return any(kind == ART_CHUNK and payload == ART_VERSION
               for kind, payload, _ in png_chunks(data))


def mark(data):
    payload = ART_VERSION
    chunk = (struct.pack('>I', len(payload)) + ART_CHUNK + payload +
             struct.pack('>I', zlib.crc32(ART_CHUNK + payload)))
    end = next(offset for kind, _, offset in png_chunks(data) if kind == b'IEND')
    return data[:end] + chunk + data[end:]


def convert(source, target, *options):
    """Retain the original item-art generation route."""
    if args.check:
        next(png_chunks(source.read_bytes()))
        return
    target.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(['gm', 'convert', str(source), *options, '-strip', str(target)], check=True)


def etch(source_data, size):
    """Map original ink and hatching to pale mint on dark pine."""
    width, height = size
    rgb = subprocess.run(['gm', 'convert', 'png:-', '-resize', f'{width}x{height}!',
                          '-depth', '8', 'rgb:-'], input=source_data,
                         capture_output=True, check=True).stdout
    if len(rgb) != width * height * 3:
        raise ValueError('Unexpected decoded RGB length')
    luminance = bytearray(width * height)
    for i in range(width * height):
        p = 3 * i
        luminance[i] = (54 * rgb[p] + 183 * rgb[p + 1] + 19 * rgb[p + 2]) >> 8
    output = bytearray(len(rgb))
    for y in range(height):
        for x in range(width):
            i = y * width + x
            p = 3 * i
            light = luminance[i]
            edge = max(abs(light - luminance[i - 1]) if x else 0,
                       abs(light - luminance[i - width]) if y else 0)
            ink = max(0, 233 - light)
            tone = min(255, int(ink * 0.58 + edge * 1.55))
            red, green, blue = rgb[p:p + 3]
            emerald = min(0.22, max(0, green - red - 12) / 270) if tone > 35 else 0
            sapphire = min(0.18, max(0, blue - green - 12) / 270) if tone > 35 else 0
            for channel in range(3):
                value = PINE[channel] + (MINT[channel] - PINE[channel]) * tone / 255
                if emerald:
                    value = value * (1 - emerald) + (56, 217, 150)[channel] * emerald
                if sapphire:
                    value = value * (1 - sapphire) + (115, 157, 255)[channel] * sapphire
                output[p + channel] = int(value)
    png = subprocess.run(['gm', 'convert', '-size', f'{width}x{height}', '-depth', '8',
                          'rgb:-', '-strip', 'png:-'], input=output,
                         capture_output=True, check=True).stdout
    return mark(png)


def prepare_gui(source_data, target, size, thumbnail=False):
    if args.check:
        output = target.read_bytes()
        if dimensions(output) != size or not treated(output):
            raise ValueError(f'GUI art needs preparation: {target}')
        return
    artwork = etch(source_data, size)
    if thumbnail:
        # Resolve busy engraving at the scale used by the card list.
        artwork = subprocess.run(
            ['gm', 'convert', 'png:-', '-resize', '64x96!', '-contrast',
             '-sharpen', '0x1', '-filter', 'point', '-resize', '256x384!',
             '-strip', 'png:-'], input=artwork, capture_output=True,
            check=True).stdout
        artwork = mark(artwork)
    target.write_bytes(artwork)


menu_sources = sorted((gui / 'menu_sketches').glob('*.png'))
for source in menu_sources:
    original = source.read_bytes()
    if dimensions(original) != (512, 342):
        raise ValueError(f'Unexpected menu sketch size: {source}')
    if args.check:
        if not treated(original):
            raise ValueError(f'GUI art needs preparation: {source}')
    elif not treated(original):
        prepare_gui(original, source, (512, 342))

for card in cards:
    name = card['id']
    source = (args.review_bundle / 'masters' / (name + '.png')) if args.review_bundle else repo / 'authoring/masters' / (name + '.png')
    if not source.is_file():
        source = repo / 'authoring/masters' / (name + '.png')
    if not source.is_file():
        raise FileNotFoundError(f'No reviewed card master for {name}')
    master = source.read_bytes()
    next(png_chunks(master))
    target = gui / 'threads' / (name + '.png')
    prepare_gui(master, target, (256, 384))
    prepare_gui(master, target.with_name(name + '_thumb.png'), (256, 384), thumbnail=True)
    if not args.gui_only:
        convert(source, assets / 'textures/item/thread_cards' / (name + '.png'), '-resize', '256x384!')
        layer = 'better_discovery_guides:item/thread_cards/' + name
        model = {'parent': 'minecraft:item/generated', 'textures': {'layer0': layer}}
        if not args.check:
            (assets / 'models/item/thread_cards' / (name + '.json')).write_text(json.dumps(model, indent=2) + '\n')
if not args.gui_only and not args.check:
    model = {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'minecraft:item/paper', 'particle': 'minecraft:item/paper'},
             'overrides': [{'predicate': {'better_discovery_guides:thread_index': c['order']},
                            'model': 'better_discovery_guides:item/thread_cards/' + c['id']} for c in cards]}
    (assets / 'models/item/thread_facsimile.json').write_text(json.dumps(model, indent=2) + '\n')

for brief in briefs:
    source = (args.review_bundle / 'lessons' / (brief['id'] + '.png')) if args.review_bundle else repo / 'authoring/lessons' / (brief['id'] + '.png')
    if not source.is_file():
        source = repo / 'authoring/lessons' / (brief['id'] + '.png')
    if not source.is_file():
        raise FileNotFoundError(f'No reviewed lesson master for {brief["id"]}')
    target = gui / 'loading_briefs' / (brief['id'] + '.png')
    if brief['id'] == 'water':
        # Preserve the approved bespoke water lesson verbatim.
        if dimensions(target.read_bytes()) != (512, 256):
            raise ValueError(f'Unexpected approved water size: {target}')
        continue
    master = source.read_bytes()
    next(png_chunks(master))
    prepare_gui(master, target, (512, 256))

print(f'{"Checked" if args.check else "Prepared"} GUI art for {len(menu_sources)} menu sketches, '
      f'{len(briefs)} lessons, and {len(cards)} cards and thumbnails.')
