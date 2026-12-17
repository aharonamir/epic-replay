"""Dumps what the S1 scan reads and what it gives, for comparing another implementation with this one on a real clip (T430).

    python tools/s1_dump.py CLIP OUT_DIR

Writes OUT_DIR/frames.raw (int32 width, int32 height, int32 count, then the grey frames, one byte a pixel, as `decoded_frames` gives them), OUT_DIR/audio.f32 (the mono samples
at 22,050 Hz as little-endian float32), OUT_DIR/meta.json (fps, the audio's offset, whether it has sound) and OUT_DIR/py.json (this scan's candidates and its per-frame curves).
"""

import json
import struct
import sys
from pathlib import Path

import numpy as np

from epic_replay.stages import s1_signals as s1


def main() -> None:
    clip, out = Path(sys.argv[1]), Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)
    fps, frames = s1.decoded_frames(clip)
    grays = list(frames)
    h, w = grays[0].shape
    with open(out / "frames.raw", "wb") as f:
        f.write(struct.pack("<iii", w, h, len(grays)))
        for g in grays:
            f.write(g.tobytes())
    y = s1.read_audio(clip)
    (out / "audio.f32").write_bytes(y.astype("<f4").tobytes())
    offset = 0.0
    has = y.size > s1.SR // 10 and float(np.abs(y).max()) > 1e-3
    if has:
        v0, a0 = s1.stream_start(clip, "v"), s1.stream_start(clip, "a")
        offset = (a0 - v0) if (v0 is not None and a0 is not None) else 0.0
    (out / "meta.json").write_text(
        json.dumps({"fps": fps, "offset": offset, "has_sound": has, "frames": len(grays)})
    )
    result, curves = s1.scan_signals(clip.name, fps, iter(grays), y, offset, 5, 0.5, True)
    (out / "py.json").write_text(
        json.dumps(
            {
                "result": result,
                "curves": {k: [float(v) for v in vals] for k, vals in curves.items()},
            }
        )
    )
    print(
        clip.name,
        fps,
        len(grays),
        "sound" if has else "no sound",
        "candidates",
        [c["frame"] for c in result["candidates"]],
    )


if __name__ == "__main__":
    main()
