"""Compare the supplied attack clip with real Minecraft renders at the same 30 fps.

Capture first: ./gradlew -I tools/client-smoke.gradle -PclawSmoke -PclawAttackReview runClient
Each game pose is held for several renders before capture to avoid the tick/frame lag
of ordinary screenshot capture. Playback then uses the reference's original timing.
"""
from pathlib import Path
import subprocess

from PIL import Image, ImageDraw, ImageFont, ImageOps

ROOT = Path(__file__).resolve().parents[1]
SHOTS = ROOT / 'build/client-smoke-run/screenshots'
WORK = ROOT / 'build/claw-attack-reference'
OUT = ROOT.parent / '临时'
VERSION = next(line.split('=', 1)[1] for line in (ROOT / 'gradle.properties')
               .read_text(encoding='utf-8').splitlines() if line.startswith('mod_version='))
FONT = ImageFont.load_default(size=18)


def main():
    WORK.mkdir(parents=True, exist_ok=True)
    subprocess.run(['ffmpeg', '-hide_banner', '-loglevel', 'error', '-y',
                    '-i', str(OUT / '攻击动画.mp4'), '-an', '-vf', 'fps=30,scale=640:360',
                    '-start_number', '0', str(WORK / 'reference-%03d.png')], check=True)
    pictures = []
    for index, path in enumerate(sorted(WORK.glob('reference-[0-9][0-9][0-9].png'))):
        source = Image.open(path).convert('RGB')
        captured = Image.open(SHOTS / f'claw-attack-reference-{index:03}.png').convert('RGB')
        game = ImageOps.pad(captured, (640, 360))
        board = Image.new('RGB', (1280, 394), (20, 31, 28))
        board.paste(source, (0, 34))
        board.paste(game, (640, 34))
        draw = ImageDraw.Draw(board)
        draw.text((12, 8), f'REFERENCE  /  {index / 30:.3f}s', font=FONT, fill='white')
        draw.text((652, 8), f'MINECRAFT {VERSION}  /  {index / 30:.3f}s',
                  font=FONT, fill=(151, 245, 190))
        pictures.append(board)
    if len(pictures) < 40:
        raise RuntimeError('Incomplete reference clip or game capture')

    stem = OUT / f'翠影爪刃-攻击对照-{VERSION}'
    stills = [0, 4, 7, 9, 15, 18, 22, 29, 33]
    contact = Image.new('RGB', (1280, 394 * len(stills)))
    for row, index in enumerate(stills):
        contact.paste(pictures[index], (0, row * 394))
    contact.save(f'{stem}.png')

    # Brief rest between loops keeps the attack's original speed easy to judge.
    loop = pictures + [pictures[-1]] * 12
    small = [picture.resize((960, 296)) for picture in loop]
    durations = [30, 30, 40] * ((len(small) + 2) // 3)
    small[0].save(f'{stem}.gif', save_all=True, append_images=small[1:],
                  duration=durations[:len(small)], loop=0)
    movie = subprocess.Popen(['ffmpeg', '-y', '-v', 'error', '-f', 'rawvideo',
                              '-pix_fmt', 'rgb24', '-s', '1280x394', '-r', '30', '-i', 'pipe:0',
                              '-an', '-c:v', 'libx264', '-crf', '18', '-pix_fmt', 'yuv420p',
                              '-movflags', '+faststart', f'{stem}.mp4'],
                             stdin=subprocess.PIPE)
    try:
        for picture in loop * 3:
            movie.stdin.write(picture.tobytes())
    finally:
        movie.stdin.close()
    if movie.wait() != 0:
        raise RuntimeError('Attack comparison encoding failed')
    print(f'Saved {len(pictures)} matched reference/game frames: {stem}')


if __name__ == '__main__':
    main()
