import sys,subprocess
if sys.argv[1].startswith('old'): open('index.html','w').write(subprocess.check_output(['git','show','26d5e45:index.html'],text=True))
