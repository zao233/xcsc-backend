#!/usr/bin/env python3
"""
Production FFmpeg video composer.

The pipeline intentionally standardizes every selected shot before the final
concat step. The final join still uses a concat filter so FFmpeg rebuilds a
clean continuous timeline instead of copying packet timestamps from MP4 files.
This avoids frozen or duplicated frames around shot boundaries when source
containers carry edit lists, AAC priming, variable frame timing, or unusual
time bases.
"""

from __future__ import annotations

import argparse
import json
import math
import os
import shlex
import subprocess
import sys
import time
from dataclasses import asdict, dataclass, field
from pathlib import Path
from typing import Any, Dict, Iterable, List, Optional, Sequence


SUPPORTED_EXTENSIONS = {".mp4", ".mov", ".mkv", ".avi"}
TARGET_WIDTH = 1920
TARGET_HEIGHT = 1080
TARGET_FPS = 30
TARGET_SAMPLE_RATE = 44100
TARGET_CHANNELS = 2
TARGET_COLOR_PRIMARIES = "bt709"
TARGET_COLOR_TRC = "bt709"
TARGET_COLOR_SPACE = "bt709"
TARGET_COLOR_RANGE = "tv"


@dataclass(frozen=True)
class Segment:
    index: int
    path: Path
    normalized_path: Path
    shot_no: Optional[int] = None
    material_id: Optional[int] = None
    file_name: str = ""


@dataclass
class MediaProbe:
    path: Path
    duration: float = 0.0
    width: int = 0
    height: int = 0
    has_audio: bool = False
    color_range: str = "unknown"
    color_space: str = "unknown"
    color_transfer: str = "unknown"
    color_primaries: str = "unknown"
    pix_fmt: str = "unknown"


@dataclass
class SkippedSegment:
    index: int
    path: str
    reason: str
    shot_no: Optional[int] = None
    material_id: Optional[int] = None


@dataclass
class ComposeResult:
    output: str
    width: int
    height: int
    fps: int
    duration: float
    used_segments: List[Dict[str, Any]] = field(default_factory=list)
    skipped_segments: List[Dict[str, Any]] = field(default_factory=list)


class JsonLogger:
    def __init__(self, log_file: Path) -> None:
        self.log_file = log_file
        self.log_file.parent.mkdir(parents=True, exist_ok=True)

    def emit(self, event: str, message: str = "", progress: Optional[int] = None, **data: Any) -> None:
        payload: Dict[str, Any] = {
            "event": event,
            "message": message,
            "timestamp": time.strftime("%Y-%m-%dT%H:%M:%S%z"),
        }
        if progress is not None:
            payload["progress"] = max(0, min(100, int(progress)))
        payload.update(data)
        line = json.dumps(payload, ensure_ascii=False)
        print(line, flush=True)
        with self.log_file.open("a", encoding="utf-8") as fp:
            fp.write(line + "\n")


class FfmpegComposer:
    def __init__(
        self,
        ffmpeg_bin: str,
        ffprobe_bin: str,
        crf: int,
        preset: str,
        timeout_minutes: int,
        logger: JsonLogger,
    ) -> None:
        self.ffmpeg_bin = ffmpeg_bin
        self.ffprobe_bin = ffprobe_bin
        self.crf = crf
        self.preset = preset
        self.timeout_seconds = max(60, timeout_minutes * 60)
        self.logger = logger
        self._filters_cache: Optional[str] = None

    def compose(self, segments: List[Segment], output: Path, work_dir: Path) -> ComposeResult:
        work_dir.mkdir(parents=True, exist_ok=True)
        normalized_dir = work_dir / "normalized"
        normalized_dir.mkdir(parents=True, exist_ok=True)

        used_segments: List[Dict[str, Any]] = []
        skipped_segments: List[SkippedSegment] = []
        total = max(1, len(segments))

        self.logger.emit(
            "info",
            "starting FFmpeg standardization pipeline",
            progress=26,
            segment_count=len(segments),
            target=f"{TARGET_WIDTH}x{TARGET_HEIGHT}",
            fps=TARGET_FPS,
            crf=self.crf,
            preset=self.preset,
        )

        for offset, segment in enumerate(segments):
            start_progress = 30 + math.floor(offset * 50 / total)
            end_progress = 30 + math.floor((offset + 1) * 50 / total)
            try:
                self._validate_segment(segment)
                probe = self.probe(segment.path)
                self.transcode_segment(segment, probe, start_progress, end_progress)
                if segment.normalized_path.exists() and segment.normalized_path.stat().st_size > 0:
                    used_segments.append(
                        {
                            "index": segment.index,
                            "shotNo": segment.shot_no,
                            "materialId": segment.material_id,
                            "source": str(segment.path),
                            "normalized": str(segment.normalized_path),
                            "sourceDuration": probe.duration,
                            "sourceWidth": probe.width,
                            "sourceHeight": probe.height,
                            "sourceColorSpace": probe.color_space,
                            "sourceColorTransfer": probe.color_transfer,
                            "sourceColorPrimaries": probe.color_primaries,
                            "sourceColorRange": probe.color_range,
                        }
                    )
                else:
                    raise RuntimeError("normalized output is empty")
            except Exception as exc:
                skipped = SkippedSegment(
                    index=segment.index,
                    shot_no=segment.shot_no,
                    material_id=segment.material_id,
                    path=str(segment.path),
                    reason=str(exc),
                )
                skipped_segments.append(skipped)
                self.logger.emit(
                    "warning",
                    "skipping unusable source video",
                    progress=end_progress,
                    segment=asdict(skipped),
                )

        if not used_segments:
            raise RuntimeError("no usable video segments after standardization")

        normalized_segments = [Path(item["normalized"]) for item in used_segments]
        concat_list = work_dir / "list.txt"
        self.write_concat_list(concat_list, normalized_segments)
        self.concat(normalized_segments, output, 82, 88)
        final_probe = self.probe(output)
        result = ComposeResult(
            output=str(output),
            width=final_probe.width or TARGET_WIDTH,
            height=final_probe.height or TARGET_HEIGHT,
            fps=TARGET_FPS,
            duration=final_probe.duration,
            used_segments=used_segments,
            skipped_segments=[asdict(item) for item in skipped_segments],
        )
        self.logger.emit("complete", "video compose completed", progress=89, result=asdict(result))
        return result

    def _validate_segment(self, segment: Segment) -> None:
        if not segment.path.exists() or not segment.path.is_file():
            raise FileNotFoundError(f"source file does not exist: {segment.path}")
        if segment.path.suffix.lower() not in SUPPORTED_EXTENSIONS:
            raise ValueError(f"unsupported video extension: {segment.path.suffix}")

    def probe(self, path: Path) -> MediaProbe:
        command = [
            self.ffprobe_bin,
            "-v",
            "error",
            "-print_format",
            "json",
            "-show_format",
            "-show_streams",
            str(path),
        ]
        completed = subprocess.run(
            command,
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
            timeout=60,
            check=False,
        )
        if completed.returncode != 0:
            raise RuntimeError(self._tail(completed.stderr or completed.stdout))
        try:
            metadata = json.loads(completed.stdout or "{}")
        except json.JSONDecodeError as exc:
            raise RuntimeError(f"ffprobe returned invalid JSON: {exc}") from exc

        streams = metadata.get("streams") or []
        video_stream = next((stream for stream in streams if stream.get("codec_type") == "video"), None)
        if not video_stream:
            raise RuntimeError("no video stream found")

        format_info = metadata.get("format") or {}
        duration = self._to_float(video_stream.get("duration")) or self._to_float(format_info.get("duration")) or 0.0
        return MediaProbe(
            path=path,
            duration=duration,
            width=int(video_stream.get("width") or 0),
            height=int(video_stream.get("height") or 0),
            has_audio=any(stream.get("codec_type") == "audio" for stream in streams),
            color_range=str(video_stream.get("color_range") or "unknown").lower(),
            color_space=str(video_stream.get("color_space") or "unknown").lower(),
            color_transfer=str(video_stream.get("color_transfer") or "unknown").lower(),
            color_primaries=str(video_stream.get("color_primaries") or "unknown").lower(),
            pix_fmt=str(video_stream.get("pix_fmt") or "unknown").lower(),
        )

    def transcode_segment(
        self,
        segment: Segment,
        probe: MediaProbe,
        progress_start: int,
        progress_end: int,
    ) -> None:
        vf = self.build_video_filter(probe)
        duration = max(probe.duration, 0.1)
        progress_duration = duration
        af = (
            f"aresample={TARGET_SAMPLE_RATE}:async=1:first_pts=0,"
            f"atrim=start=0:duration={duration:.6f},asetpts=PTS-STARTPTS,apad,"
            f"aformat=sample_rates={TARGET_SAMPLE_RATE}:channel_layouts=stereo"
        )
        command = [
            self.ffmpeg_bin,
            "-y",
            "-hide_banner",
            "-nostdin",
            "-stats_period",
            "1",
            "-progress",
            "pipe:1",
            "-fflags",
            "+genpts",
            "-i",
            str(segment.path),
        ]
        if not probe.has_audio:
            command.extend(["-f", "lavfi", "-i", f"anullsrc=r={TARGET_SAMPLE_RATE}:cl=stereo"])

        command.extend(["-map", "0:v:0"])
        command.extend(["-map", "0:a:0" if probe.has_audio else "1:a:0"])
        command.extend(["-vf", vf])
        command.extend(
            [
                "-af",
                af,
                "-shortest",
                "-fps_mode",
                "cfr",
                "-c:v",
                "libx264",
                "-preset",
                self.preset,
                "-crf",
                str(self.crf),
                "-profile:v",
                "high",
                "-level",
                "4.1",
                "-pix_fmt",
                "yuv420p",
                "-x264-params",
                "keyint=60:min-keyint=30:scenecut=40:colorprim=bt709:transfer=bt709:colormatrix=bt709:range=tv",
                "-color_primaries",
                TARGET_COLOR_PRIMARIES,
                "-color_trc",
                TARGET_COLOR_TRC,
                "-colorspace",
                TARGET_COLOR_SPACE,
                "-color_range",
                TARGET_COLOR_RANGE,
                "-c:a",
                "aac",
                "-b:a",
                "192k",
                "-ar",
                str(TARGET_SAMPLE_RATE),
                "-ac",
                str(TARGET_CHANNELS),
                "-movflags",
                "+faststart",
                "-avoid_negative_ts",
                "make_zero",
                "-max_muxing_queue_size",
                "2048",
                "-t",
                f"{duration:.6f}",
                "-video_track_timescale",
                "30000",
                str(segment.normalized_path),
            ]
        )
        self.run_ffmpeg(
            command,
            f"standardizing segment {segment.index}",
            progress_start,
            progress_end,
            progress_duration,
        )

    def build_video_filter(self, probe: MediaProbe) -> str:
        geometry = (
            f"scale=w={TARGET_WIDTH}:h={TARGET_HEIGHT}:force_original_aspect_ratio=decrease:"
            "force_divisible_by=2:flags=lanczos+accurate_rnd+full_chroma_int+full_chroma_inp,"
            f"pad={TARGET_WIDTH}:{TARGET_HEIGHT}:(ow-iw)/2:(oh-ih)/2:color=black,"
            f"setpts=PTS-STARTPTS,fps=fps={TARGET_FPS}:round=near,setpts=N/({TARGET_FPS}*TB),setsar=1,format=yuv420p,"
            "setparams=range=tv:color_primaries=bt709:color_trc=bt709:colorspace=bt709"
        )
        if self.has_filter("zscale"):
            color = self._zscale_color_filter(probe)
            return f"{color},{geometry}"
        color = self._scale_color_prefix(probe)
        return f"{color},{geometry}"

    def _zscale_color_filter(self, probe: MediaProbe) -> str:
        matrix = self._zscale_matrix(probe)
        transfer = self._zscale_transfer(probe)
        primaries = self._zscale_primaries(probe)
        source_range = "full" if probe.color_range == "pc" else "limited"

        if self._is_hdr(probe):
            return (
                f"zscale=matrixin={matrix}:transferin={transfer}:primariesin={primaries}:"
                f"rangein={source_range}:transfer=linear:npl=100,"
                "format=gbrpf32le,"
                "tonemap=tonemap=hable:desat=0:peak=100,"
                "zscale=matrix=709:transfer=709:primaries=709:range=limited:dither=error_diffusion"
            )

        return (
            f"zscale=matrixin={matrix}:transferin={transfer}:primariesin={primaries}:"
            f"rangein={source_range}:matrix=709:transfer=709:primaries=709:"
            "range=limited:dither=error_diffusion"
        )

    def _scale_color_prefix(self, probe: MediaProbe) -> str:
        matrix = self._scale_matrix(probe)
        source_range = "pc" if probe.color_range == "pc" else "tv"
        return f"scale=in_color_matrix={matrix}:out_color_matrix=bt709:in_range={source_range}:out_range=tv"

    def concat(self, segments: Sequence[Path], output: Path, progress_start: int, progress_end: int) -> None:
        if not segments:
            raise RuntimeError("no normalized segments to concatenate")
        command = [
            self.ffmpeg_bin,
            "-y",
            "-hide_banner",
            "-nostdin",
            "-stats_period",
            "1",
            "-progress",
            "pipe:1",
        ]
        for segment in segments:
            command.extend(["-i", str(segment)])

        filter_parts: List[str] = []
        concat_inputs: List[str] = []
        for index in range(len(segments)):
            filter_parts.append(
                f"[{index}:v:0]setpts=PTS-STARTPTS,"
                f"fps=fps={TARGET_FPS}:round=near,setpts=N/({TARGET_FPS}*TB),format=yuv420p[v{index}]"
            )
            filter_parts.append(
                f"[{index}:a:0]asetpts=PTS-STARTPTS,"
                f"aformat=sample_rates={TARGET_SAMPLE_RATE}:channel_layouts=stereo[a{index}]"
            )
            concat_inputs.append(f"[v{index}][a{index}]")

        filter_parts.append(
            f"{''.join(concat_inputs)}concat=n={len(segments)}:v=1:a=1[vout][aout]"
        )
        command.extend(
            [
                "-filter_complex",
                ";".join(filter_parts),
                "-map",
                "[vout]",
                "-map",
                "[aout]",
                "-fps_mode",
                "cfr",
                "-c:v",
                "libx264",
                "-preset",
                self.preset,
                "-crf",
                str(self.crf),
                "-profile:v",
                "high",
                "-level",
                "4.1",
                "-pix_fmt",
                "yuv420p",
                "-x264-params",
                "keyint=60:min-keyint=30:scenecut=40:colorprim=bt709:transfer=bt709:colormatrix=bt709:range=tv",
                "-color_primaries",
                TARGET_COLOR_PRIMARIES,
                "-color_trc",
                TARGET_COLOR_TRC,
                "-colorspace",
                TARGET_COLOR_SPACE,
                "-color_range",
                TARGET_COLOR_RANGE,
                "-c:a",
                "aac",
                "-b:a",
                "192k",
                "-ar",
                str(TARGET_SAMPLE_RATE),
                "-ac",
                str(TARGET_CHANNELS),
                "-avoid_negative_ts",
                "make_zero",
                "-max_muxing_queue_size",
                "2048",
                "-video_track_timescale",
                "30000",
                "-movflags",
                "+faststart",
                str(output),
            ]
        )
        self.run_ffmpeg(command, "concatenating standardized segments", progress_start, progress_end, None)
        if not output.exists() or output.stat().st_size <= 0:
            raise RuntimeError("concat produced an empty output file")

    def run_ffmpeg(
        self,
        command: Sequence[str],
        stage: str,
        progress_start: int,
        progress_end: int,
        expected_duration: Optional[float],
    ) -> None:
        self.logger.emit(
            "ffmpeg_start",
            stage,
            progress=progress_start,
            command=self._redact_command(command),
        )
        started = time.monotonic()
        last_emit = 0.0
        output_tail: List[str] = []
        process = subprocess.Popen(
            list(command),
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            text=True,
            encoding="utf-8",
            errors="replace",
        )
        assert process.stdout is not None
        try:
            for raw_line in process.stdout:
                line = raw_line.strip()
                if line:
                    output_tail = (output_tail + [line])[-60:]
                if time.monotonic() - started > self.timeout_seconds:
                    process.kill()
                    raise TimeoutError(f"{stage} timed out after {self.timeout_seconds} seconds")
                progress = self._progress_from_line(line, progress_start, progress_end, expected_duration)
                if progress is not None and time.monotonic() - last_emit >= 1:
                    self.logger.emit("progress", stage, progress=progress)
                    last_emit = time.monotonic()
            return_code = process.wait(timeout=5)
        except Exception:
            process.kill()
            process.wait(timeout=5)
            raise

        if return_code != 0:
            raise RuntimeError(f"{stage} failed: {self._tail(os.linesep.join(output_tail))}")
        self.logger.emit("progress", stage, progress=progress_end)

    def has_filter(self, name: str) -> bool:
        if self._filters_cache is None:
            completed = subprocess.run(
                [self.ffmpeg_bin, "-hide_banner", "-filters"],
                capture_output=True,
                text=True,
                encoding="utf-8",
                errors="replace",
                timeout=30,
                check=False,
            )
            self._filters_cache = completed.stdout + completed.stderr
        return name in self._filters_cache

    @staticmethod
    def write_concat_list(path: Path, files: Iterable[Path]) -> None:
        with path.open("w", encoding="utf-8", newline="\n") as fp:
            for file_path in files:
                safe_path = str(file_path.resolve()).replace("\\", "/").replace("'", "'\\''")
                fp.write(f"file '{safe_path}'\n")

    @staticmethod
    def _progress_from_line(
        line: str,
        progress_start: int,
        progress_end: int,
        expected_duration: Optional[float],
    ) -> Optional[int]:
        if not expected_duration or expected_duration <= 0:
            return None
        if not line.startswith("out_time_"):
            return None
        parts = line.split("=", 1)
        if len(parts) != 2:
            return None
        key, value = parts[0], parts[1]
        seconds = 0.0
        if key in {"out_time_ms", "out_time_us"}:
            seconds = max(0.0, FfmpegComposer._to_float(value) / 1_000_000)
        elif key == "out_time":
            seconds = FfmpegComposer._duration_text_to_seconds(value)
        if seconds <= 0:
            return None
        ratio = max(0.0, min(1.0, seconds / expected_duration))
        return progress_start + math.floor((progress_end - progress_start) * ratio)

    @staticmethod
    def _duration_text_to_seconds(text: str) -> float:
        pieces = text.split(":")
        if len(pieces) != 3:
            return 0.0
        hours, minutes, seconds = pieces
        return FfmpegComposer._to_float(hours) * 3600 + FfmpegComposer._to_float(minutes) * 60 + FfmpegComposer._to_float(seconds)

    @staticmethod
    def _to_float(value: Any) -> float:
        try:
            if value is None:
                return 0.0
            return float(value)
        except (TypeError, ValueError):
            return 0.0

    @staticmethod
    def _tail(text: str, limit: int = 2000) -> str:
        clean = (text or "").strip()
        return clean if len(clean) <= limit else clean[-limit:]

    @staticmethod
    def _redact_command(command: Sequence[str]) -> str:
        return " ".join(shlex.quote(str(part)) for part in command)

    @staticmethod
    def _is_hdr(probe: MediaProbe) -> bool:
        return (
            probe.color_transfer in {"smpte2084", "arib-std-b67"}
            or probe.color_primaries == "bt2020"
            or probe.color_space in {"bt2020nc", "bt2020c", "bt2020_ncl", "bt2020_cl"}
        )

    @staticmethod
    def _zscale_matrix(probe: MediaProbe) -> str:
        matrix_map = {
            "bt709": "709",
            "smpte170m": "170m",
            "bt470bg": "470bg",
            "smpte240m": "240m",
            "bt2020nc": "2020_ncl",
            "bt2020_ncl": "2020_ncl",
            "bt2020c": "2020_cl",
            "bt2020_cl": "2020_cl",
        }
        return matrix_map.get(probe.color_space, FfmpegComposer._heuristic_matrix(probe, zscale=True))

    @staticmethod
    def _zscale_transfer(probe: MediaProbe) -> str:
        transfer_map = {
            "bt709": "709",
            "smpte170m": "601",
            "bt470bg": "470bg",
            "bt470m": "470m",
            "smpte240m": "240m",
            "linear": "linear",
            "iec61966-2-1": "iec61966-2-1",
            "smpte2084": "smpte2084",
            "arib-std-b67": "arib-std-b67",
            "bt2020-10": "2020_10",
            "bt2020-12": "2020_12",
        }
        return transfer_map.get(probe.color_transfer, "709")

    @staticmethod
    def _zscale_primaries(probe: MediaProbe) -> str:
        primary_map = {
            "bt709": "709",
            "smpte170m": "170m",
            "bt470bg": "470bg",
            "bt470m": "470m",
            "smpte240m": "240m",
            "bt2020": "2020",
        }
        return primary_map.get(probe.color_primaries, FfmpegComposer._heuristic_matrix(probe, zscale=True))

    @staticmethod
    def _scale_matrix(probe: MediaProbe) -> str:
        matrix_map = {
            "bt709": "bt709",
            "smpte170m": "bt601",
            "bt470bg": "bt601",
            "smpte240m": "smpte240m",
            "bt2020nc": "bt2020",
            "bt2020_ncl": "bt2020",
            "bt2020c": "bt2020",
            "bt2020_cl": "bt2020",
        }
        return matrix_map.get(probe.color_space, FfmpegComposer._heuristic_matrix(probe, zscale=False))

    @staticmethod
    def _heuristic_matrix(probe: MediaProbe, zscale: bool) -> str:
        if probe.width >= 1280 or probe.height >= 720:
            return "709" if zscale else "bt709"
        return "170m" if zscale else "bt601"


def load_segments(job: Dict[str, Any], temp_dir: Path) -> List[Segment]:
    raw_segments = job.get("segments") or []
    segments: List[Segment] = []
    for index, item in enumerate(raw_segments, start=1):
        source = Path(str(item.get("path") or "")).expanduser().resolve()
        normalized = temp_dir / "normalized" / f"segment_{index:05d}.mp4"
        segments.append(
            Segment(
                index=index,
                path=source,
                normalized_path=normalized,
                shot_no=_optional_int(item.get("shotNo")),
                material_id=_optional_int(item.get("materialId")),
                file_name=str(item.get("fileName") or source.name),
            )
        )
    return segments


def _optional_int(value: Any) -> Optional[int]:
    try:
        if value is None or value == "":
            return None
        return int(value)
    except (TypeError, ValueError):
        return None


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Compose normalized 1080p MP4 video with FFmpeg.")
    parser.add_argument("--job", required=True, type=Path, help="Path to compose job JSON.")
    parser.add_argument("--result", required=True, type=Path, help="Path to result JSON to write.")
    parser.add_argument("--ffmpeg", default="ffmpeg", help="FFmpeg executable path.")
    parser.add_argument("--ffprobe", default="ffprobe", help="FFprobe executable path.")
    parser.add_argument("--crf", default=18, type=int, help="x264 CRF, lower means higher quality.")
    parser.add_argument("--preset", default="slow", help="x264 preset, e.g. slow or veryslow.")
    parser.add_argument("--timeout-minutes", default=480, type=int, help="Per-command timeout.")
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    job_path = args.job.resolve()
    result_path = args.result.resolve()
    with job_path.open("r", encoding="utf-8-sig") as fp:
        job = json.load(fp)

    output = Path(str(job["output"])).expanduser().resolve()
    temp_dir = Path(str(job.get("tempDir") or output.parent)).expanduser().resolve()
    log_file = temp_dir / "compose.log"
    logger = JsonLogger(log_file)

    try:
        segments = load_segments(job, temp_dir)
        if not segments:
            raise ValueError("compose job contains no segments")
        composer = FfmpegComposer(
            ffmpeg_bin=args.ffmpeg,
            ffprobe_bin=args.ffprobe,
            crf=max(0, min(51, args.crf)),
            preset=args.preset,
            timeout_minutes=args.timeout_minutes,
            logger=logger,
        )
        result = composer.compose(segments, output, temp_dir)
        result_path.parent.mkdir(parents=True, exist_ok=True)
        with result_path.open("w", encoding="utf-8") as fp:
            json.dump(asdict(result), fp, ensure_ascii=False, indent=2)
        return 0
    except Exception as exc:
        logger.emit("error", str(exc), progress=100)
        return 1


if __name__ == "__main__":
    sys.exit(main())
