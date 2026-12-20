"""Terminal output: time-stamped steps, spinners, progress bars, countdowns.

Everything the tool does goes through these functions, so the terminal shows
exactly what is happening and how long each part takes. No extra libraries.
"""

import itertools
import sys
import threading
import time

TTY = sys.stdout.isatty()  # spinners/bars only in a real terminal, not in a log file
_lock = threading.Lock()
_FRAMES = "⠋⠙⠹⠸⠼⠴⠦⠧⠇⠏"


def _ts() -> str:
    return time.strftime("%H:%M:%S")


def _print(symbol: str, msg: str, indent: int = 0) -> None:
    with _lock:
        if TTY:
            sys.stdout.write("\r\033[K")  # clear a spinner line, if any
        print(f"[{_ts()}] {'  ' * indent}{symbol} {msg}", flush=True)


def title(msg: str) -> None:
    with _lock:
        print(f"\n\033[1m{msg}\033[0m" if TTY else f"\n{msg}", flush=True)


def step(msg: str, indent: int = 0) -> None:
    _print("▶", msg, indent)


def info(msg: str, indent: int = 1) -> None:
    _print("·", msg, indent)


def ok(msg: str, indent: int = 0) -> None:
    _print("✓", msg, indent)


def warn(msg: str, indent: int = 0) -> None:
    _print("!", msg, indent)


def fail(msg: str, indent: int = 0) -> None:
    _print("✗", msg, indent)


def bar(fraction: float, msg: str, width: int = 28) -> None:
    """Redraw one progress bar line, e.g. converting  [#####------] 40%."""
    fraction = max(0.0, min(1.0, fraction))
    filled = int(width * fraction)
    line = f"[{_ts()}]   {msg} [{'#' * filled}{'-' * (width - filled)}] {fraction * 100:3.0f}%"
    with _lock:
        if TTY:
            sys.stdout.write("\r\033[K" + line)
            sys.stdout.flush()
        elif fraction >= 1.0:
            print(line, flush=True)


def bar_done() -> None:
    if TTY:
        with _lock:
            sys.stdout.write("\n")
            sys.stdout.flush()


def countdown(seconds: float, msg: str) -> None:
    """Wait `seconds`, showing a bar that fills up and the seconds left."""
    end = time.time() + seconds
    while (left := end - time.time()) > 0:
        bar(1 - left / seconds, f"{msg} ({left:4.0f}s left)")
        time.sleep(0.25)
    bar(1.0, f"{msg} (done)      ")
    bar_done()


class Spinner:
    """Animated 'still working' line with a running seconds counter.

        with Spinner("copying video to phone"):
            ...slow work...
    The text can be changed while it spins: sp.text = "new text".
    """

    def __init__(self, text: str, indent: int = 1):
        self.text, self.indent = text, indent
        self._stop = threading.Event()
        self._start = 0.0
        self._thread: threading.Thread | None = None

    @property
    def elapsed(self) -> float:
        return time.time() - self._start

    def _run(self) -> None:
        for frame in itertools.cycle(_FRAMES):
            if self._stop.wait(0.1):
                break
            with _lock:
                sys.stdout.write(f"\r\033[K[{_ts()}] {'  ' * self.indent}{frame} "
                                 f"{self.text} ({self.elapsed:.0f}s)")
                sys.stdout.flush()

    def __enter__(self) -> "Spinner":
        self._start = time.time()
        if TTY:
            self._thread = threading.Thread(target=self._run, daemon=True)
            self._thread.start()
        else:
            info(f"{self.text}...", self.indent)
        return self

    def __exit__(self, *exc) -> None:
        self._stop.set()
        if self._thread:
            self._thread.join()
            with _lock:
                sys.stdout.write("\r\033[K")
                sys.stdout.flush()


def table(rows: list[tuple[str, ...]], header: tuple[str, ...]) -> None:
    widths = [max(len(str(r[i])) for r in [header, *rows]) for i in range(len(header))]
    line = lambda r: "  " + "  ".join(str(c).ljust(w) for c, w in zip(r, widths))
    with _lock:
        print(line(header))
        print("  " + "  ".join("-" * w for w in widths))
        for r in rows:
            print(line(r))
