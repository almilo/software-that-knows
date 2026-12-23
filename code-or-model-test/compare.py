"""python3 compare.py 1|2 result.json : differences by kind. The result after the first different state of a library is not counted."""
import json,sys,collections
import os; U=os.path.dirname(os.path.abspath(__file__))+'/'; v=int(sys.argv[1]); E=json.load(open(U+f'expected{v}.json')); R=json.load(open(sys.argv[2])); C=json.load(open(U+'cases.json'))
sys.stdout.reconfigure(errors='replace'); k=collections.Counter(); ex={}; total=bad=0
low=lambda r:[[x.lower() if i else '' for i,x in enumerate(map(str,y))] for y in r]
for i,(c,e,r) in enumerate(zip(C,E,R)):
    for op,x,y in zip(c['ops'],e,r):
        total+=1; t=None; n=op[0]
        if 'crash' in y: t='crash'
        elif x.get('error')!=y.get('error'):
            t='error expected' if x.get('error') else 'error, not expected'
            if n=='returnList' and op[1]=='a9': t=None   # an account without a member record: the spec allows both
        elif not x.get('error'):
            if 'rows' in x:
                a=[[str(z) for z in q][0 if n=='searchCatalog' else 1:] for q in x['rows']]; b=[[str(z) for z in q][0 if n=='searchCatalog' else 1:] for q in y['rows']]
                if sorted(a)!=sorted(b): t='rows'
                elif a!=b and not(v==1 and n=='returnList'):
                    spec=[q for q in a if any(z in ' '.join(q[-4:]) for z in('Émile','A_B','100%','eXtreme'))]
                    t='order' if [q for q in a if q not in spec]!=[q for q in b if q not in spec] else 'order of special characters (open in the spec)'
                if not t and x['message']!=y.get('message'): t='message'
            elif x['done']!=y['done']: t='done, not refused' if y['done'] else 'refused, not done'
            elif x['messages']!=y['messages']: t='more messages than the first' if x['messages'][0] in y['messages'] else 'wrong message'
        if not t and x['loans']!=y['loans']: t='stored data'
        if t:
            k[n,t]+=1; ex.setdefault((n,t),(i,op,{q:z for q,z in x.items() if q!='loans'},{q:z for q,z in y.items() if q!='loans'}))
            if 'open in' not in t: bad+=1
        if x['loans']!=y.get('loans'): break
print(sys.argv[2].split('/')[-1],'checked',total,'wrong',bad)
for q,n in k.most_common(): print('  ',n,q,str(ex[q])[:420] if len(sys.argv)>3 else '')
