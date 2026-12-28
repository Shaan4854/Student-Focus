#!/usr/bin/env python3
"""Original loopable, non-musical rain texture, offline and reproducible; no third-party samples.
Only needed to regenerate the packaged PCM; Python 3 with numpy. No network.
"""
from pathlib import Path
import numpy as np
import wave
rng=np.random.default_rng(1876)
rate=16000
n=rate*8
f=np.fft.rfftfreq(n,1/rate)
# Smooth random bands occupy the low-mid canopy and higher raindrop texture; no melody or tonal loop.
def band(lo,hi):
    white=rng.standard_normal(n)
    win=(1-np.exp(-(f/lo)**2))*np.exp(-(f/hi)**2)
    return np.fft.irfft(np.fft.rfft(white)*win,n)
t=np.arange(n)*2*np.pi/n
rain=.82*band(100,2600)*(1+.07*np.cos(t)+.04*np.sin(3*t))+.25*band(1100,4300)
rain*=.064/np.sqrt(np.mean(rain*rain))
p=Path(__file__).resolve().parents[1]/'app/src/main/res/raw/quiet_rain.wav'
p.parent.mkdir(parents=True,exist_ok=True)
x=np.rint(rain*32767).clip(-32767,32767).astype('<i2')
with wave.open(str(p),'wb') as w:
    w.setparams((1,2,rate,n,'NONE','not compressed'))
    w.writeframes(x.tobytes())
print(f'{p.name}: {n} samples, peak={20*np.log10(np.max(np.abs(x))/32767):.2f} dBFS, RMS={20*np.log10(np.sqrt(np.mean(x.astype(float)**2))/32767):.2f} dBFS')
