import sys,subprocess
v=sys.argv[1]; old=False
open('index.html','w').write(subprocess.check_output(['git','show',('02a007e' if old else '51e9841')+':index.html'],text=True)); print('VERSION UNDER TEST','old' if old else 'new')
