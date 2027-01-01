import sys,subprocess,collections,re
f=sys.argv[1]
t=subprocess.run(['jfr','print','--events','jdk.ExecutionSample','--stack-depth','64',f],capture_output=True,text=True).stdout
n=0;incl=collections.Counter();leaf=collections.Counter();hal=collections.Counter()
for ev in t.split('jdk.ExecutionSample {')[1:]:
    if 'sampledThread = "Server thread"' not in ev: continue
    fr=[re.sub(r'line:.*','',l).strip() for l in ev.split('stackTrace = [')[1].split('\n')[1:] if '(' in l]
    if not fr or any('crowd.' in x for x in fr): continue
    n+=1; leaf[fr[0]]+=1
    for x in set(fr): incl[x]+=1
    h=[x for x in fr if 'com.halcyon' in x]
    if h: hal[h[-1]]+=1; hal['*any*']+=1
print('samples',n)
for name,c,k in (('INCL',incl,45),('LEAF',leaf,15),('HALCYON entry',hal,30)):
    print('==',name)
    for x,v in c.most_common(k): print(f'{100*v/n:5.1f}% {x[:130]}')
