import json,re,collections
import os; T=os.path.dirname(os.path.abspath(__file__))+'/'; names=json.load(open(T+'names.json')); v={x['finding']:x for x in json.load(open(T+'verdicts.json'))}
F={x['id']:x for c in 'pq' for l in json.load(open(T+f'lists-{c}.json')).values() for x in l}
assert set(F)==set(v),(len(F),len(v))
ids=[f'{c}{i}' for c in 'PQ' for i in range(1,7)]
hit=collections.defaultdict(set); part=collections.defaultdict(set); kind=collections.defaultdict(collections.Counter)
for f,x in v.items():
    s=names[f.split('.')[0]]; t=x['verdict']
    for e in re.findall(r'[PQ]\d',t): (part if 'partial' in t else hit)[s].add(e)
    kind[s]['error' if re.match(r'[PQ]\d',t) else t.split()[0]]+=1
print('list   '+' '.join(ids)+'   other false partial')
for s in sorted(names.values(),key=lambda s:(s[0],s)): print(f'{s:6} '+' '.join(' X' if e in hit[s] else ' ~' if e in part[s] else ' .' for e in ids),'  ',kind[s]['other'],kind[s]['false'],kind[s]['partial'])
def u(p): return set().union(*(hit[s] for s in names.values() if s[0] in p))
for n,p in (('A','a'),('B notes','b'),('machine only','c'),('C = B + machine','bc'),('A + machine','ac')): print(n,len(u(p)),sorted(u(p)),'false',sum(kind[s]['false'] for s in names.values() if s[0] in p),'other',sum(kind[s]['other'] for s in names.values() if s[0] in p),'findings',sum(sum(kind[s].values()) for s in names.values() if s[0] in p))
for p in 'ab': print(p,'mean errors for one agent of 6:',sum(len(hit[s]) for s in names.values() if s[0]==p)/6)
