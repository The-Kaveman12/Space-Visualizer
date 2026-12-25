# Pulls the test songs out of a clone of github.com/SoundSafari/CC0-1.0-Music (a --filter=blob:none clone is enough).
# Usage, from any scratch folder:  python3 get.py CLONE; decode each mp3 to mono 48 kHz .f32 with ffmpeg; python3 reference.py; node score.mjs tune
import subprocess,os,sys,json
D=sys.argv[1]; names=[l for l in subprocess.run(['git','-C',D,'ls-tree','-r','-z','--name-only','HEAD'],capture_output=True).stdout.decode('utf8','replace').split('\0') if l]
W={'tune':{'house':'128 housecopter','dubstep':'DUBSTEP ATTACK 6','dnb174':'Two_Heads_-_174bpm','punk':'HoliznaCC0 - Punk','metal':'GIGA METAL','reggae':'Sunny Rasta','funk':'HoliznaCC0 - Make Funk','rock':'House Of The Rising Sun','edm':'High Technologic Beat Explosion','bigband':'Walk_That_Dog','bollywood':'Bollywood Groove','piano':'Nostalgic Piano','dub':'Sunday Dub','orchestral':'Epic Boss Battle','hiphop':'Hippety Hop'},
'held':{'bass_house':'125 booty bass','dubstep2':'DUBSTEP ATTACK 8','dance':'Ok_All_Right_Yeah','techno':'Techno Try','metal2':'MAXI_METAL','punk2':'Be a good punk','reggae2':'Kaotik ice cream truck reggae','funk2':'nanorandomfunk','trance':'Blippy Trance','bebop':'BeBop for Joey','cumbia':'Cumbish','trailer':'Strength of the Titans','lofi':'Study and Relax','breaks':'Zap Master','ambient':'Infinite Peace','synthwave':'Back In The 80s','bossfight':'Dropda Basstion city','bach':'Brandenburg Concerto III','hiphop2':'Beat Thee'}}
os.makedirs('music',exist_ok=True); man=[]
for grp,d in W.items():
    for g,n in d.items():
        m=[x for x in names if n in x]
        if not m: print('missing',n); continue
        f=f'music/{grp}_{g}.mp3'
        if not os.path.exists(f):
            b=subprocess.run(['git','-C',D,'cat-file','blob','HEAD:'+m[0]],capture_output=True,timeout=120).stdout
            if b[:3]!=b'ID3' and b[:1]!=b'\xff': print('not mp3',m[0],b[:60]); continue
            open(f,'wb').write(b)
        man.append((grp,g,m[0]))
json.dump(man,open('music/list.json','w'),indent=0); print(len(man))
