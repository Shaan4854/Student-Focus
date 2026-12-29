#!/usr/bin/env python3
"""Recreate original non-musical noise beds (NumPy required, no network or samples)."""
from pathlib import Path
import argparse
import wave
import numpy as np

RATE = 16_000
DURATION = 16
N = RATE * DURATION
F = np.fft.rfftfreq(N, 1 / RATE)


def make(seed, power, lowpass):
    """Frequency-domain random texture; FFT defines a circular series with no reset step."""
    rng = np.random.default_rng(seed)
    white = rng.standard_normal(N)
    # Keep bass controlled even on narrow-band phone speakers; power 1=pink, 2=brown.
    scale = (np.maximum(F, 75) / 300) ** (-power / 2)
    scale *= (1 - np.exp(-(F / 75) ** 2)) * np.exp(-(F / lowpass) ** 4)
    noise = np.fft.irfft(np.fft.rfft(white) * scale, N)
    # Taper just the tiny join to a common zero without a perceptible fade/pulse.
    # Circular construction already limits spectral discontinuity; make the PCM join exact.
    edge = RATE // 200  # 5ms
    ramp = np.sin(np.linspace(0, np.pi / 2, edge)) ** 2
    noise[:edge] *= ramp
    noise[-edge:] *= ramp[::-1]
    noise *= 0.06 / np.sqrt(np.mean(noise * noise))
    assert np.max(np.abs(noise)) < .35
    return np.rint(noise * 32767).astype('<i2')


def generate(out):
    out.mkdir(parents=True, exist_ok=True)
    for name, seed, power, cutoff in [('pink_noise', 7913, 1, 5200), ('brown_noise', 19263, 2, 3300)]:
        pcm = make(seed, power, cutoff)
        dest = out / (name + '.wav')
        with wave.open(str(dest), 'wb') as wav:
            wav.setparams((1, 2, RATE, N, 'NONE', 'not compressed'))
            wav.writeframes(pcm.tobytes())
        print(f'{dest.name}: {N} samples, max={np.max(np.abs(pcm))}, rms={np.sqrt(np.mean(pcm.astype(float)**2)):.1f}')


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--out', type=Path, default=Path(__file__).resolve().parents[1] / 'app/src/main/res/raw')
    generate(p.parse_args().out)
