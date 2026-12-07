"""Assemble the slow-motion emerald claw review into contact sheets and videos.

Capture first: ./gradlew -I tools/client-smoke.gradle -PclawSmoke -PclawReview runClient
The server runs at 2 ticks/s during capture, so each frame carries its own game time
(script tick + render partial). Playback resamples that to real 20 ticks/s speed.
Output: build/claw-review/ (per-segment sheets, realtime.mp4 and slow4x.mp4).
"""
from pathlib import Path
import csv
import subprocess
import sys

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
SHOTS = ROOT / 'build/client-smoke-run/screenshots'
OUT = ROOT / 'build/claw-review'
FONT = ImageFont.load_default(size=20)
# Script ticks from ClawMotionReview: swing at 32, charge at 58, release at 88.
SEGMENTS = {
    'draw': (-.5, 24, 1),
    'swing': (31.5, 56, .5),
    'charge': (57.5, 88, 1),
    'release': (87.5, 112, .5),
}


def frames():
    rows = []
    with open(SHOTS / 'claw-review.csv', newline='') as handle:
        for name, tick, partial, phase in csv.reader(handle):
            rows.append((int(tick) + float(partial), name, phase))
    return rows


def nearest(rows, time):
    return min(rows, key=lambda row: abs(row[0] - time))


def labelled(row, size):
    image = Image.open(SHOTS / row[1]).convert('RGB').resize(size)
    draw = ImageDraw.Draw(image)
    draw.rectangle((0, 0, 260, 28), fill=(0, 0, 0))
    draw.text((6, 3), f't={row[0]:6.2f}  {row[2]}', font=FONT, fill=(150, 255, 190))
    return image


def sheet(rows, name, start, end, step, columns=5, size=(768, 432)):
    picks = []
    t = start
    while t <= end + 1e-6:
        picks.append(nearest(rows, t))
        t += step
    rows_count = (len(picks) + columns - 1) // columns
    board = Image.new('RGB', (size[0] * columns, size[1] * rows_count), (16, 18, 22))
    for i, row in enumerate(picks):
        board.paste(labelled(row, size), ((i % columns) * size[0], (i // columns) * size[1]))
    board.save(OUT / f'{name}.png')


def video(rows, name, speed):
    fps = 30
    start, end = rows[0][0], rows[-1][0]
    process = subprocess.Popen(['ffmpeg', '-y', '-v', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24',
                                '-s', '1280x720', '-r', str(fps), '-i', 'pipe:0', '-an', '-c:v', 'libx264',
                                '-crf', '18', '-pix_fmt', 'yuv420p', '-movflags', '+faststart',
                                str(OUT / f'{name}.mp4')], stdin=subprocess.PIPE)
    t = start
    while t <= end:
        process.stdin.write(labelled(nearest(rows, t), (1280, 720)).tobytes())
        t += 20 / fps * speed
    process.stdin.close()
    process.wait()


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    rows = frames()
    only = [key for key in sys.argv[1:] if key != 'video'] or list(SEGMENTS)
    for key in only:
        start, end, step = SEGMENTS[key]
        sheet(rows, key, start, end, step)
    if 'video' in sys.argv[1:] or not sys.argv[1:]:
        video(rows, 'realtime', 1)
        video(rows, 'slow4x', .25)


if __name__ == '__main__':
    main()
