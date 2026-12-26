import sys,subprocess
v=sys.argv[1]
if v.startswith('old'): open('index.html','w').write(subprocess.check_output(['git','show','02a007e:index.html'],text=True))
s=open('index.html').read()
only={'worm':1,'hole':0,'zoom':2,'ring':3,'star':4,'web':5,'neb':6}
k=[n for n in only if n in v]; pick=f'view.want={only[k[0]]}' if k else 'view.want=(n>>4)%7'
if 'noguard' in v: a='  if (HDR) {\n    guard.reverse();'; assert a in s; s=s.replace(a,'  if (false) {\n    guard.reverse();')
a='window.viz = { audio,'; assert s.count(a)==1
s=s.replace(a,"let n=0; setInterval(()=>{ if(!ready(SCENES[0]))return; "+pick+"; if(view.scene!==view.want&&ready(SCENES[view.want])){arrive();console.warn('scene '+view.scene)} n++; shock(); shock(); if(window.snap||typeof snap==='function')snap(); if(n%30===0)console.warn('alive '+n+' frames '+(view.frames|0)); },1000);\n"+a)
open('index.html','w').write(s)
