import sys,subprocess
if sys.argv[1].startswith('old'): open('index.html','w').write(subprocess.check_output(['git','show','v1.5.0:index.html'],text=True))
