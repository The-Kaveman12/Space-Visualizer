import sys
v=sys.argv[1]; s=open('index.html').read()
def r(a,b):
    global s; assert s.count(a)==1,(s.count(a),a); s=s.replace(a,b)
lock={'worm1':1,'noguard1':1,'noguard2':1,'old1':1,'old2':1,'hole':0,'zoom':2,'star':4,'web':5,'neb':6}.get(v)
if v.startswith('noguard'): r('  if (HDR) {\n    guard.reverse();','  if (false) {\n    guard.reverse();')
if v=='old1': s=s.replace('dFdx(tw)','.002').replace('dFdy(tw)','.002')
if v=='old2': r('if(lens[i].w<.004) continue; ',''); r('if(h2.x>.72) continue; ',''); r('float g=uShock[i]; if(g>=1.) continue; float x','float g=uShock[i]; float x')
pick=f'view.want={lock}' if lock is not None else 'view.want=(n>>4)%7'
r('window.viz = { audio,',"let n=0; console.warn('variant "+v+"'); setInterval(()=>{ if(!ready(SCENES[0]))return; "+pick+"; if(view.scene!==view.want&&ready(SCENES[view.want])){arrive();console.warn('scene '+view.scene)} n++; shock(); snap(); if(n%20===0)console.warn('alive '+n+' px '+view.pixels); },1000);\nwindow.viz = { audio,")
open('index.html','w').write(s); print('VARIANT',v)
