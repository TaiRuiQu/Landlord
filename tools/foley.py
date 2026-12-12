"""Edit the original, project-specific ElevenLabs SFX v3 takes. No network or synthesizers.
Requires NumPy, SciPy and FFmpeg. The Minecraft mod only needs the finished Ogg files."""
from pathlib import Path
import json, subprocess
import numpy as np
from scipy.io import wavfile
from scipy import signal

root = Path(__file__).resolve().parents[1]
source = root / 'tools/recordings'
assets = root / 'src/main/resources/assets/landlord'
out = assets / 'sounds'
out.mkdir(parents=True, exist_ok=True)
rate = 48000

def ms(amount):
    return round(amount * rate / 1000)

def fade(x, attack=1.8, tail=28):
    y = x.copy()
    y[:ms(attack)] *= np.linspace(0,1,ms(attack))
    y[-ms(tail):] *= np.linspace(1,0,ms(tail))
    return y

def take(name, start=0, length=3000, speed=1, bright=15000, low=75, tail=27):
    sr, data = wavfile.read(source / (name+'.wav'))
    assert sr == rate and data.dtype == np.int16
    y = data.astype(float) / 32768
    if y.ndim == 2:
        y = y.mean(axis=1)
    y = y[ms(start):ms(start+length)]
    if speed != 1:
        y = signal.resample_poly(y,100,round(speed*100))
    y = signal.sosfilt(signal.butter(2,[low,bright],btype='bandpass',fs=rate,output='sos'),y)
    y = fade(y,1.25,tail)
    return y / np.max(np.abs(y))

def mix(*parts):
    y = np.zeros(max(ms(t)+len(x) for t,amp,x in parts))
    for t, amp, x in parts:
        y[ms(t):ms(t)+len(x)] += amp*x
    return y / np.max(np.abs(y))

# Brass point, the heavier seal, and wood all have different attacks. The double knock on
# a rejected action is deliberately dull. Preserve the quiet second contact on the map.
drum = take('muster-1',0,1200,1,12500,36,155)
rim = take('muster-3',0,950,1.08,13500,45,135)
takes = {
    'tap': [('tap1',.59,take('wood-2',10,170,1.22,7800)),('tap2',.55,take('wood-1',13,175,1.25,8200))],
    'leaf': [('leaf',.67,take('paper-1',52,620,1.28,10300,180,78))],
    'atlas': [('atlas',.66,take('paper-2',35,715,1,12300,130,65))],
    'pin': [('pin',.72,mix((0,.33,take('wood-2',9,158,1.15)),(6,1,take('pin-2',7,305))))],
    'seal': [('seal',.75,mix((0,1,take('seal-1',15,460,1.2)),(1,.72,take('wood-2',10,185,.89))))],
    'blocked': [('blocked',.62,mix((0,.95,take('seal-3',12,125,.84,3200)),
                                   (95,.75,take('wood-1',12,186,.77,3000))))],
    'trade': [('trade',.69,take('trade-3',88,687,1,13000,140,65))],
    'study': [('study',.53,take('study-4',226,860,.83,11500,140,75))],
    'muster': [('muster',.80,mix((0,.70,rim),(210,.57,take('muster-1',0,695,1.19,11500,47,100)),
                               (515,1,drum)))],
    'banner': [('banner',.58,mix((0,.90,take('banner-2',0,2160,.79,9500,100,280)),
                                 (0,.75,drum)))],
}
definition = {}
preview=[]
for event,variants in takes.items():
    definition[event]={'subtitle':'subtitles.landlord.'+event,'sounds':['landlord:'+key for key,level,x in variants]}
    for key,level,x in variants:
        y = (level*x).astype('<f4')
        subprocess.run(['ffmpeg','-v','error','-y','-f','f32le','-ar',str(rate),'-ac','1','-i','pipe:0',
                        '-fflags','+bitexact','-c:a','libvorbis','-q:a','6','-map_metadata','-1',
                        str(out/(key+'.ogg'))],input=y.tobytes(),check=True)
        t = subprocess.check_output(['ffmpeg','-v','error','-i',str(out/(key+'.ogg')),'-f','f32le','-'])
        decoded = np.frombuffer(t,dtype='<f4')
        peak = np.max(np.abs(decoded))
        assert .15 < peak < .98 and abs(len(decoded)-len(y)) < 1600
        print('%-9s %4d ms   peak %4.1f dBFS' % (key,round(len(decoded)/rate*1000),20*np.log10(peak)))
        preview.extend([decoded,np.zeros(ms(325))])
(assets/'sounds.json').write_text(json.dumps(definition,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
dest = root/'docs/preview'
dest.mkdir(parents=True,exist_ok=True)
subprocess.run(['ffmpeg','-v','error','-y','-f','f32le','-ar',str(rate),'-ac','1','-i','pipe:0',
                '-c:a','libmp3lame','-q:a','2','-map_metadata','-1',str(dest/'foley.mp3')],
               input=np.concatenate(preview).astype('<f4').tobytes(),check=True)
