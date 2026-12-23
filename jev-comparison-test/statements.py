"""Cuts the spec into statements: steps, bullets, rules, table rows. No open questions, no vision."""
import re,json
P='SCRATCH/test/orig/'; out=[]
def add(w,t):
    t=re.sub(r'\s+',' ',re.sub(r'\*\*|`|\[([^\]]*)\]\([^)]*\)',lambda m:m[1] or '',t)).strip()
    if len(t)>12: out.append(dict(id=f's{len(out)+1}',where=w,text=t))
for f in ('UC-001-search-catalog','UC-002-borrow-book','UC-003-return-book'):
    uc=f[:6]+' '+f[7:].replace('-',' '); h2=h3=''; skip=True
    for blk in re.split(r'\n(?=#|\d+\. |- |\*\*Trigger)|\n\n',open(P+'use_cases/'+f+'.md').read()):
        b=blk.strip(); m=re.match(r'(#+) (.*)',b)
        if m:
            if len(m[1])==2: h2,h3=m[2],''; skip=h2.startswith('Overview')
            elif len(m[1])==3: h3=m[2]
            b=b[len(m[0]):].strip()
        if skip or not b or b.startswith(('**Flow','_None')) or 'Use case ends' in b or 'Use case continues' in b: continue
        add(f'{uc}, {h3 or h2}',re.sub(r'^(\d+\.|-) ','',re.sub(r'\*\*Flow:\*\*','',b)))
ent=''
for l in re.sub(r'\n  +',' ',open(P+'entity_model.md').read()).split('\n'):
    m=re.match(r'#+ (.*)',l)
    if m: ent=m[1]
    elif l.startswith('|') and not re.match(r'\|[\s:-]+\|',l) and 'Attribute' not in l and '| ---' not in l: add('Entity model, '+ent,l.strip().strip('|'))
    elif l.startswith('- '): add('Entity model, '+ent,l[2:])
for l in open(P+'requirements.md'):
    if re.match(r'\| (FR-001|FR-002|FR-003|FR-004|FR-007|NFR-003|NFR-005|NFR-007)',l): add('Requirements',l.strip().strip('|'))
for l in open(P+'glossary.md'):
    if l.startswith('|') and not re.match(r'\|[\s:-]+\|',l) and '| ---' not in l and 'Definition' not in l: add('Glossary',l.strip().strip('|'))
json.dump(out,open('statements.json','w'),ensure_ascii=False,indent=0)
for x in out: print(x['id'],x['where'],'|',x['text'][:150])
