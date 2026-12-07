"""Package actual Minecraft captures at the production animation rate (20 Hz)."""
from pathlib import Path
import subprocess
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
SHOTS = ROOT / 'build/client-smoke-run/screenshots'
OUT = ROOT.parent / '临时'
VERSION = next(line.split('=', 1)[1] for line in (ROOT / 'gradle.properties')
               .read_text(encoding='utf-8').splitlines() if line.startswith('mod_version='))
FONT = ImageFont.load_default(size=18)


def frame(name, label):
    picture = Image.open(SHOTS / f'claw-{name}.png').convert('RGB')
    draw = ImageDraw.Draw(picture)
    draw.rectangle((8, 8, 715, 37), fill=(22, 32, 29))
    draw.text((16, 13), f'EMERALD CLAW {VERSION} / {label}', font=FONT, fill=(164, 255, 212))
    return picture


def main():
    pictures = [frame(f'draw-motion-{age:03}', f'DRAW / {age / 20:.2f}s') for age in range(28)]
    ready = frame('right-first-ready', 'LOW REVERSE GUARD')
    pictures += [ready] * 8
    for age in range(145):
        label = ('DIP + RISING CUT' if age < 6 else 'HIGH FOLLOW-THROUGH' if age < 11 else
                 'CURVED RECOVERY' if age < 22 else 'LOW GUARD' if age < 28 else
                 'RING ROLL + CATCH' if age < 44 else
                 'HELD INSPECTION' if age < 128 else 'RETURN TO GUARD')
        pictures.append(frame(f'motion-{age:03}', f'{label} / {age / 20:.2f}s'))
    pictures += [ready] * 10
    gif = OUT / f'翠影爪刃-动作预览-{VERSION}.gif'
    pictures[0].save(gif, save_all=True, append_images=pictures[1:], duration=50, loop=0)
    movie = OUT / f'翠影爪刃-动作预览-{VERSION}.mp4'
    process = subprocess.Popen(['ffmpeg', '-y', '-v', 'error', '-f', 'rawvideo', '-pix_fmt', 'rgb24',
                '-s', f'{ready.width}x{ready.height}', '-r', '20', '-i', 'pipe:0',
                '-an', '-c:v', 'libx264', '-crf', '18', '-pix_fmt', 'yuv420p', '-movflags', '+faststart',
                str(movie)], stdin=subprocess.PIPE)
    try:
        for picture in pictures:
            process.stdin.write(picture.tobytes())
    finally:
        process.stdin.close()
    if process.wait() != 0:
        raise RuntimeError('ffmpeg preview encoding failed')
    stages = [('right-first-ready', 'LOW REVERSE GUARD'),
              ('right-first-draw-catch', 'DRAW / RING CATCH'),
              ('motion-007', 'HIGH FOLLOW-THROUGH / 0.35s'),
              ('motion-015', 'RECOVERY / 0.75s'),
              ('right-first-ring-catch', 'INSPECT / RING CATCH'),
              ('right-first-inspect-110', 'INSPECT / HOLD'),
              ('left-first-strike', 'LEFT HAND / CUT'),
              ('right-third-strike', 'THIRD PERSON / CUT')]
    board = Image.new('RGB', (1280, 1432))
    for i, (name, label) in enumerate(stages):
        picture = frame(name, label).resize((640, 358))
        board.paste(picture, ((i % 2) * 640, (i // 2) * 358))
    board.save(OUT / f'翠影爪刃-动作实机-{VERSION}.png')
    print('Saved actual Minecraft draw/attack/inspection previews to', OUT)


if __name__ == '__main__':
    main()
