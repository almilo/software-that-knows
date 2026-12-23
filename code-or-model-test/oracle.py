"""The reference: written from the text of the spec only, before any application exists. python3 oracle.py 1|2 -> expected results"""
import json,sys,datetime as D
v=int(sys.argv[1]); import os; U=os.path.dirname(os.path.abspath(__file__))+'/'; P=D.datetime.fromisoformat; out=[]
for c in json.load(open(U+'cases.json')):
    d=c['data']; B={b['id']:b for b in d['books']}; L=[dict(l) for l in d['loans']]; role={a['id']:a['role'] for a in d['accounts']}; mem={m['accountId']:m['id'] for m in d['members']}; res=[]
    act=lambda **k:[l for l in L if not l['returnedAt'] and all(l[x]==y for x,y in k.items())]
    key=lambda b:(b['title'].lower(),b['author'].lower(),b['isbn'])
    for op in c['ops']:
        n,a=op[0],op[1]; now=P(op[-1]); r={}; m=mem.get(a)
        if n=='searchCatalog':
            t=op[2].strip().lower(); ws=[t] if v==1 else t.split()
            hit=[b for b in B.values() if not t or all(any(w in b[f].lower() for f in('title','author','isbn')) for w in ws)]
            r=dict(rows=[[b['id'],b['title'],b['author'],b['isbn'],str(b['copies']-len(act(bookId=b['id'])))] for b in sorted(hit,key=key)])
            r['message']=None if hit else 'The catalog contains no books yet.' if not B else 'No books match your search.'
        elif role[a]!='MEMBER': r=dict(error=True)
        elif n=='borrow':
            b=B[op[2]]; T=b['title']; mine=act(memberId=m)
            if m is None: r=dict(error=True)
            else:
                old=any(now-P(l['borrowedAt'])>D.timedelta(days=21) for l in mine)
                msg=(f'All copies of {T} are on loan.' if b['copies']-len(act(bookId=b['id']))<=0 else f'You already have {T} at home.' if act(memberId=m,bookId=b['id'])
                  else 'Return your overdue books first.' if v==2 and old else None)
                if not msg and len(mine)>=(5 if v==1 else 3): msg='You have five books at home. Return one before you borrow another.' if v==1 else 'You have reached the limit of three books. Return one before you borrow another.'
                if not msg: L.append(dict(id=f'new{len(L)}',bookId=b['id'],memberId=m,borrowedAt=op[3],returnedAt=None))
                r=dict(done=not msg,messages=[msg or f'You borrowed {T}.'])
        elif n=='returnList':
            mine=sorted(act(memberId=m) if m else [],key=lambda l:(l['borrowedAt'],key(B[l['bookId']])))
            r=dict(rows=[[l['id'],B[l['bookId']]['title'],B[l['bookId']]['author'],l['borrowedAt']] for l in mine],message=None if mine else 'You have no books at home.')
        else:
            l=next(x for x in L if x['id']==op[2])
            if m and l['memberId']==m and not l['returnedAt']: l['returnedAt']=op[3]; r=dict(done=True,messages=[f"You returned {B[l['bookId']]['title']}."])
            else: r=dict(error=True)
        r['loans']=sorted('|'.join([l['bookId'],l['memberId'],l['borrowedAt'],l['returnedAt'] or 'null']) for l in L); res.append(r)
    out.append(res)
json.dump(out,open(U+f'expected{v}.json','w'),ensure_ascii=False)
