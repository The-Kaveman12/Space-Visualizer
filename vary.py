import sys,subprocess
v=sys.argv[1]; p='index.html'; s=open(p).read()
def r(a,b):
    global s
    assert s.count(a)==1,(v,s.count(a),a); s=s.replace(a,b)
if v=='old': s=subprocess.check_output(['git','show','704cba5:index.html'],text=True)
if v=='nodraw': r("  if (!open.length) return;\n  stars();","  return;\n  stars();")
if v=='nocompile': r("  if (!open.length) return;\n  stars();","  return;\n  stars();"); r("HEAD + '#define GLASS\\n' + src('post-f')","HEAD + src('post-f')")
if v=='nostars': r("  stars();   ","  ")
if v=='nocontinue': r("if(max(far.x,far.y)>40.*uPx) continue;","")
if v=='flat': r("  if(g.x>=.5){ o=","  if(g.x<.5){ o=vec4(.2,.2,.2,1); return; }\n  if(g.x>=.5){ o=")
open(p,'w').write(s)
