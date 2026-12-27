import sys
v=sys.argv[1]; s=open('index.html').read()
def r(a,b):
    global s; assert s.count(a)==1,(s.count(a),a); s=s.replace(a,b)
kind='asis' if v in('all1','all2','noguard1','noguard2') else 'stay' if v in('worm1','hole','zoom','star') else 'skipworm'
if kind=='stay': r('if (v.auto && a.kind &&','if (false && a.kind &&')
if kind=='skipworm': r('&& !travelling()) go(v.want + 1);','&& !travelling()) go(v.want === 0 ? 2 : v.want + 1);')
r('function arrive(){\n',"function arrive(){\n  console.warn('scene ' + view.want);\n")
open('index.html','w').write(s); print('VARIANT IS',kind)
