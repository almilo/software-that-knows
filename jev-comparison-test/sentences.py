"""python3 sentences.py workbench.html -> JSON list of {id, text, sources}"""
import re,html,json,sys
s=open(sys.argv[1]).read(); out=[]
for m in re.finditer(r'<li id="(n-\d+)" class="sentence[^"]*"([^>]*)>(.*?)</li>',s,re.S):
    src=re.search(r'data-src="([^"]*)"',m[2]); t=re.search(r'title="([^"]*)"',m[2])
    out.append(dict(id=m[1],text=html.unescape(re.sub(r'<[^>]+>','',m[3])),src=(src[1].split() if src else []),title=html.unescape(t[1]) if t else ''))
json.dump(out,sys.stdout,ensure_ascii=False,indent=0)
