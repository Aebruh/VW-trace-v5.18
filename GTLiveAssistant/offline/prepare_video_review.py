"""Prepare local, authorized practice/tutorial footage for manual review.

No network downloads, game interaction, OCR, or automatic labeling.
Requires ffmpeg and ffprobe. Supply a local video and explicit segment bounds.
"""
import argparse
import csv
import json
import pathlib
import subprocess

FIELDS = ["image", "source", "timestamp_seconds", "diagnosis", "status",
          "pulse", "temperature", "incisions", "broken", "shattered",
          "bleeding", "site", "visibility", "modifiers", "feedback",
          "readable", "reviewer", "notes"]

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("video", type=pathlib.Path)
    p.add_argument("output", type=pathlib.Path)
    p.add_argument("--source", required=True, help="Video URL or source identifier")
    p.add_argument("--start", type=float, required=True)
    p.add_argument("--end", type=float, required=True)
    p.add_argument("--interval", type=float, default=1.0)
    a = p.parse_args()
    if not a.video.is_file():
        p.error("Local video file is missing")
    if not (0 <= a.start < a.end and 0.25 <= a.interval <= 60):
        p.error("Invalid segment or sampling interval")
    if (a.end-a.start)/a.interval > 2000:
        p.error("Use shorter review segments (at most 2000 frames per run)")
    a.output.mkdir(parents=True, exist_ok=False)
    metadata = json.loads(subprocess.check_output([
        "ffprobe", "-v", "error", "-show_entries", "format=duration",
        "-of", "json", str(a.video)], text=True))
    duration = float(metadata["format"]["duration"])
    if a.end > duration + 0.05:
        p.error("End exceeds video duration")
    with (a.output / "review.csv").open("w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=FIELDS)
        writer.writeheader()
        i = 0
        while a.start + i*a.interval < a.end:
            timestamp = a.start + i*a.interval
            name = f"frame-{i:05d}.png"
            subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-ss",
                            f"{timestamp:.3f}", "-i", str(a.video),
                            "-frames:v", "1", str(a.output/name)], check=True)
            if not (a.output/name).is_file():
                raise RuntimeError(f"No frame returned at {timestamp:.3f}")
            writer.writerow({"image":name, "source":a.source,
                             "timestamp_seconds":f"{timestamp:.3f}",
                             "readable":"unreviewed"})
            i += 1
    print(f"Extracted {i} frames; all labels are unreviewed.")

if __name__ == "__main__":
    main()
