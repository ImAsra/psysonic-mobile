#!/usr/bin/env python3
"""A small music library with invented names for the iPad screenshot job (ios-ipad-sim.yml).

Silent WAV files at a low sample rate, tagged with ID3 (mutagen), and a drawn cover.png per
album (standard library only). Nothing here comes from a real collection.

usage: ipad-sim-library.py <folder>
"""

import math
import struct
import sys
import wave
import zlib
from pathlib import Path

from mutagen.id3 import TALB, TCON, TDRC, TIT2, TPE1, TPE2, TRCK
from mutagen.wave import WAVE

# artist, album, year, genre, cover colours (Catppuccin Mocha), titles
ALBUMS = [
    ("The Lanterns", "Glass Harbour", 2024, "Indie", ("cba6f7", "89b4fa"),
     ["Tide Lines", "Lighthouse Static", "Harbour Lights", "Salt and Paper", "Northbound",
      "Low Bridges", "Quiet Engines", "Last Ferry"]),
    ("The Lanterns", "Small Lights", 2021, "Indie", ("f5c2e7", "fab387"),
     ["Porchlight", "Matchbox", "Small Lights", "Candle Weather", "Embers"]),
    ("Mira Vale", "Northern Static", 2023, "Electronic", ("89dceb", "b4befe"),
     ["Signal Fade", "Aurora Loop", "Cold Radio", "Polar Drift", "White Noise Garden",
      "Frequency", "Static Bloom"]),
    ("Copper Fields", "Slow Weather", 2022, "Folk", ("f9e2af", "a6e3a1"),
     ["Rain on Tin", "Fieldnotes", "Porch Swing", "Barley", "Morning Fog", "The Long Field"]),
    ("Night Orchard", "Paper Satellites", 2025, "Synthwave", ("f38ba8", "cba6f7"),
     ["Orbit", "Paper Moon Drive", "Neon Orchard", "Satellite Hearts", "Midnight Relay",
      "Afterburn", "Starfold", "Return Signal"]),
    ("Ada Rook", "Low Tide Signals", 2021, "Ambient", ("94e2d5", "74c7ec"),
     ["Shoreline", "Drift I", "Drift II", "Kelp Forest", "Undertow", "Sea Glass"]),
    ("Velvet Transit", "Afterglow Lines", 2026, "Electronic", ("eba0ac", "f5c2e7"),
     ["Night Bus", "Platform Nine", "Afterglow", "Transfer", "Last Stop", "Terminal Bloom",
      "City Hum"]),
    ("Echo Parlour", "Small Hours", 2020, "Jazz", ("fab387", "f9e2af"),
     ["Half Past Two", "Velvet Room", "Blue Hour", "Brushes", "Late Set", "Closing Time"]),
    ("Juniper Lane", "Open Roads", 2024, "Folk", ("a6e3a1", "94e2d5"),
     ["Mile Marker", "Dust and Chrome", "Open Roads", "Rest Stop", "Westward", "Homecoming",
      "Long Way Round"]),
]

SAMPLE_RATE = 4000
COVER_SIZE = 500
BASE = "1e1e2e"


def rgb(hex_colour):
    return tuple(int(hex_colour[i:i + 2], 16) for i in (0, 2, 4))


def duration_seconds(title):
    """Between 2:30 and 5:00, fixed per title."""
    return 150 + zlib.crc32(title.encode()) % 151


def write_png(path, size, pixel):
    raw = bytearray()
    for y in range(size):
        raw.append(0)
        for x in range(size):
            raw.extend(pixel(x, y))

    def chunk(tag, data):
        return (struct.pack(">I", len(data)) + tag + data
                + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF))

    header = struct.pack(">IIBBBBB", size, size, 8, 2, 0, 0, 0)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
                     + chunk(b"IDAT", zlib.compress(bytes(raw), 6)) + chunk(b"IEND", b""))


def cover(path, colours, index):
    """A diagonal gradient with rings around a point that moves from album to album."""
    a, b, base = rgb(colours[0]), rgb(colours[1]), rgb(BASE)
    angle = index * 2.4
    cx, cy = 0.5 + 0.22 * math.cos(angle), 0.5 + 0.22 * math.sin(angle)
    last = 2 * (COVER_SIZE - 1)

    def pixel(x, y):
        t = (x + y) / last
        colour = [a[i] + (b[i] - a[i]) * t for i in range(3)]
        d = math.hypot(x / COVER_SIZE - cx, y / COVER_SIZE - cy)
        if d < 0.45 and abs((d * 9) % 1 - 0.5) < 0.09:
            colour = [c * 0.6 + base[i] * 0.4 for i, c in enumerate(colour)]
        return bytes(int(c) for c in colour)

    write_png(path, COVER_SIZE, pixel)


def track(path, artist, album, year, genre, number, total, title):
    with wave.open(str(path), "wb") as out:
        out.setnchannels(1)
        out.setsampwidth(1)
        out.setframerate(SAMPLE_RATE)
        out.writeframes(bytes([128]) * (SAMPLE_RATE * duration_seconds(title)))
    audio = WAVE(str(path))
    audio.add_tags()
    for frame in (TIT2(encoding=3, text=title), TPE1(encoding=3, text=artist),
                  TPE2(encoding=3, text=artist), TALB(encoding=3, text=album),
                  TRCK(encoding=3, text=f"{number}/{total}"), TDRC(encoding=3, text=str(year)),
                  TCON(encoding=3, text=genre)):
        audio.tags.add(frame)
    audio.save()


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    root = Path(sys.argv[1])
    tracks = 0
    for index, (artist, album, year, genre, colours, titles) in enumerate(ALBUMS):
        folder = root / artist / album
        folder.mkdir(parents=True, exist_ok=True)
        cover(folder / "cover.png", colours, index)
        for number, title in enumerate(titles, start=1):
            track(folder / f"{number:02d} - {title}.wav", artist, album, year, genre,
                  number, len(titles), title)
            tracks += 1
    print(f"{len(ALBUMS)} albums, {tracks} tracks in {root}")


if __name__ == "__main__":
    main()
