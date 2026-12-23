import json,sys
from KEY import FWD,BACK
for v in sys.argv[1:]:
    T={x['id']:x['text'] for x in json.load(open(f'm/{v}.json'))}; L=json.load(open(f'run/{v}/findings.json')); ids={x['id'] for x in L}; ok=set(); r=[]
    for e in [e for e in FWD if e[0]==v]:
        f={i for i in ids if i in T and any(t in T[i] for t in FWD[e])}; b=ids&set(BACK[e]); ok|=f|b; r.append(f"{e}:{'F' if f else '-'}{'B' if b else '-'}")
    print(v,'read',len(ids),'on an error',len(ok),' '.join(r))
    for x in L:
        if x['id'] not in ok: print('   ',x['id'],x['reason'])
