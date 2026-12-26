import sys,subprocess
v=sys.argv[1]; old=v in ('zoom','star','web','neb','old1','old2')
open('index.html','w').write(subprocess.check_output(['git','show',('02a007e' if old else '51e9841')+':index.html'],text=True)); print('VERSION UNDER TEST','old' if old else 'new')
