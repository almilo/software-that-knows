"""python3 score.py threshold version... : a person reads an item when p(same) is below the threshold"""
import json,sys; from KEY import FWD,BACK
th=float(sys.argv[1])
for v in sys.argv[2:]:
    o=json.load(open(f'out/{v}.json')); V=v[0]; fl=[x for x in o if x['p']['same']+x['p'].get('technical',0)<th]; F=[x for x in fl if x['dir']=='fwd']; K=[x for x in fl if x['dir']=='back']; ok=set(); r=[]
    for e in [e for e in FWD if e[0]==V]:
        f=[x['id'] for x in F if any(t in x['text'] for t in FWD[e])]; b=[x['id'] for x in K if x['id'] in BACK[e]]; ok|=set(f+b); r.append(f"{e}:{'F' if f else '-'}{'B' if b else '-'}")
    print(f"{v} th {th}: read {len(F)}+{len(K)} of {len(o)}; of these on an error {len(ok)}; "+' '.join(r))
