"""Makes the examples: library data that the original spec allows, and a sequence of calls. Fixed before the agents start."""
import random,json,datetime as D
r=random.Random(2026); NOW=D.datetime(2026,10,10,12,0); f=lambda t:t.strftime('%Y-%m-%dT%H:%M:%S')
TIT=['Clean Code','clean code','Refactoring','refactoring','Zebra','100% Java','A_B','The Art of Code','Domain-Driven Design','eXtreme Programming','Émile','Art']
AUT=['Robert Martin','kent beck','Kent Beck','Ann Lee, Bo Kim','Zoe Adams','ann lee']
ISB=['9780132350884','9780321125217','9780321278654','9780134757599','9780201485677','9780201616224','9780135957059','9780131177055']
TERM=['','','  ','clean',' CODE ','978','beck','zzz','Clean Code','100%','%','_','a_b','9780132350884','art','LEE','clean  code','é']
out=[]
for n in range(480):
    nb=r.choice([0,1,2,3,5,8,8,8]); nm=r.choice([1,2,2,3]); base=NOW-D.timedelta(days=r.choice([0,1,30,200]))
    acc=[dict(id='lib',username='librarian',role='LIBRARIAN')]+[dict(id=f'a{i}',username=f'user{i}',role='MEMBER') for i in range(1,nm+1)]; mem=[dict(id=f'm{i}',accountId=f'a{i}',name=f'Member {i}',email=f'm{i}@example.org') for i in range(1,nm+1)]
    if r.random()<.1: acc.append(dict(id='a9',username='nobody',role='MEMBER'))
    ti=r.sample(TIT,nb) if r.random()<.5 else [r.choice(TIT) for _ in range(nb)]
    books=[dict(id=f'b{i+1}',title=ti[i],author=r.choice(AUT),isbn=ISB[i],copies=r.choice([1,1,2,3,4])) for i in range(nb)]; r.shuffle(books)
    loans=[]; act={}
    def add(m,b,active):
        t=NOW-D.timedelta(days=r.choice([0,1,3,13,14,15,20,21,22,28,29,30,31,45,90]),minutes=r.randrange(1,600))
        if active:
            on=[l for l in loans if not l['returnedAt']]
            if sum(l['bookId']==b['id'] for l in on)>=b['copies'] or any(l['bookId']==b['id'] and l['memberId']==m['id'] for l in on) or sum(l['memberId']==m['id'] for l in on)>=5: return
            back=None
        else: back=f(min(t+D.timedelta(hours=r.choice([0,1,24,240])),NOW))
        loans.append(dict(id=f'l{len(loans)+1}',bookId=b['id'],memberId=m['id'],borrowedAt=f(t),returnedAt=back))
    for m in mem:
        for b in r.sample(books,min(len(books),r.choice([0,1,2,3,4,5,5,6]))): add(m,b,r.random()<.85)
    for _ in range(r.choice([0,0,2,4])):
        if books: add(r.choice(mem),r.choice(books),False)
    ops=[]; t=NOW
    for _ in range(7):
        a=r.choice([x['id'] for x in acc if x['id'][0]=='a']) if r.random()<.88 else 'lib'; t+=D.timedelta(minutes=r.choice([1,30,60*24,60*24*7])); k=r.choice(['search','borrow','borrow','list','return','return'])
        mine=[l['id'] for l in loans if 'a'+l['memberId'][1:]==a and not l['returnedAt']]
        if k=='search': ops.append(['searchCatalog',a,r.choice(TERM),f(t)])
        elif k=='list': ops.append(['returnList',a,f(t)])
        elif k=='borrow' and books: ops.append(['borrow',a,r.choice(books)['id'],f(t)])
        elif k=='return' and loans: ops.append(['returnBook',a,r.choice(mine) if mine and r.random()<.8 else r.choice(loans)['id'],f(t)])
        if len(ops)and ops[-1][0] in('borrow','returnBook') and r.random()<.4: ops.append([ 'returnList',a,f(t)])
    out.append(dict(data=dict(accounts=acc,members=mem,books=books,loans=loans),ops=ops))
json.dump(out,open(__import__('os').path.dirname(__import__('os').path.abspath(__file__))+'/cases.json','w'),ensure_ascii=False); import collections; print(len(out),collections.Counter(o[0] for c in out for o in c['ops']))
