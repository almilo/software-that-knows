"""Known errors in copies of the library model. Fixed before JEV saw any test copy."""
import re
B=open('SCRATCH/am/app-model/domains/book-library/model/book-library.ttl').read()
def cut(s,start,end):  # remove from start to end (both included)
    i=s.index(start); j=s.index(end,i)+len(end); return s[:i]+s[j:]
def sub(a,b,n=1):
    def f(s):
        assert s.count(a)==n,(a,s.count(a)); return s.replace(a,b)
    return f
def same_book(s):
    i=s.index('  sh:message "You already have'); i=s.rindex(',\n[',0,i); j=s.index('lib:S-UC002-A2 ]',i)+len('lib:S-UC002-A2 ]'); return s[:i]+s[j:]
def after(anchor,a,b):
    def f(s):
        i=s.index(anchor); j=s.index(a,i); return s[:j]+b+s[j+len(a):]
    return f
V={'Z':[('Z1','limit message says four books',after('lib:MemberShape sh:sparql [\n  a sh:SPARQLConstraint ; sh:prefixes lib: , app: ;','You have five books','You have four books')),
        ('Z2','ISBN has 10 digits',sub('sh:pattern "^[0-9]{13}$"','sh:pattern "^[0-9]{10}$"')),
        ('Z3','third sort value (ISBN) is missing',after('lib:SearchCatalog a app:View','\n                [ sh:path lib:isbn ; prov:wasDerivedFrom lib:S-UC001-BR004 ] )',' )')),
        ('Z4','librarian can borrow too',after('lib:BorrowBook a app:Action','app:actor lib:memberRole {|','app:actor lib:librarianRole {| prov:wasDerivedFrom lib:FR-003 |} , lib:memberRole {|'))],
   'X':[('X1','loan limit is 6',sub('HAVING (COUNT(?loan) > 5)','HAVING (COUNT(?loan) > 6)')),
        ('X2','search does not look in the ISBN',sub('app:searchOn ( lib:title lib:author lib:isbn )','app:searchOn ( lib:title lib:author )')),
        ('X3','rule missing: one active loan for the same book',same_book),
        ('X4','librarian can return too',after('lib:ReturnBook a app:Action','app:actor lib:memberRole {|','app:actor lib:librarianRole {| prov:wasDerivedFrom lib:FR-004 |} , lib:memberRole {|')),
        ('X5','other text when no book matches',sub('app:noMatchText "No books match your search."','app:noMatchText "Please enter a different search text."')),
        ('X6','available copies: returned loans count too',sub('?loan lib:book $this ; app:state lib:Active }','?loan lib:book $this }'))],
   'Y':[('Y1','catalog sorted by author first',lambda s:(lambda a,b:s.replace(a,'@@').replace(b,a).replace('@@',b))('sh:path lib:title ; app:ignoreCase true','sh:path lib:author ; app:ignoreCase true')),
        ('Y2','author order does not ignore case',sub('[ sh:path lib:title ; app:ignoreCase true ; prov:wasDerivedFrom lib:S-UC001-BR004 , lib:OQ-013','[ sh:path lib:title ; prov:wasDerivedFrom lib:S-UC001-BR004 , lib:OQ-013')),
        ('Y3','title has at most 100 characters',after('lib:BookShape a sh:NodeShape','sh:maxLength 200','sh:maxLength 100')),
        ('Y4','return page shows returned loans too',after('lib:ReturnBooks a app:View','  app:inState lib:Active {| prov:wasDerivedFrom lib:S-UC003-Main |} ;\n','')),
        ('Y5','borrowing stores only the date',after('lib:LoanShape a sh:NodeShape','sh:path lib:borrowedAt ; sh:datatype xsd:dateTime','sh:path lib:borrowedAt ; sh:datatype xsd:date')),
        ('Y6','rule missing: ISBN is unique',lambda s:cut(s,'    [ sh:path lib:isbn ; app:unique true ;','lib:S-EM-Book ] ,\n'))]}
open('m/base.ttl','w').write(B)
for v,l in V.items():
    s=B
    for i,d,f in l: s=f(s)
    open(f'm/{v}.ttl','w').write(s)
import json; json.dump({v:{i:d for i,d,_ in l} for v,l in V.items()},open('errors.json','w'),indent=1)
