import java.io.*; import java.nio.file.*; import java.time.*; import java.util.*;
import org.apache.jena.rdf.model.*; import org.apache.jena.riot.*; import org.apache.jena.datatypes.xsd.XSDDatatype;
import org.softwarethatknows.app.core.*;
// args: vocabulary, then R|P:name=file,file
public class ReturnBookAddPet {
  static final String D="https://example.org/data#"; static String ns; static LocalDateTime NOW=LocalDateTime.of(2026,12,20,9,0);
  static Resource n(String x){return ResourceFactory.createResource(ns+x);} static Property p(String x){return ResourceFactory.createProperty(ns,x);} static Resource d(String x){return ResourceFactory.createResource(D+x);}
  static Model read(String s){var m=ModelFactory.createDefaultModel(); RDFParser.fromString("@prefix d: <"+D+"> . @prefix lib: <https://example.org/book-library#> . @prefix pc: <https://example.org/pet-clinic#> . @prefix xsd: <http://www.w3.org/2001/XMLSchema#> .\n"+s,Lang.TURTLE).parse(m.getGraph()); return m;}
  static String person(String x){return "d:u-"+x+" a lib:Account ; lib:username \""+x+"\" ; lib:role lib:memberRole . d:m-"+x+" a lib:Member ; lib:name \""+x+"\" ; lib:account d:u-"+x+" .\n";}
  static String book(String x,int c){return "d:"+x+" a lib:Book ; lib:title \"Title "+x+"\" ; lib:copies "+c+" .\n";}
  static String loan(String id,String m,String b,String at,String back){return "d:"+id+" a lib:Loan ; lib:member d:m-"+m+" ; lib:book d:"+b+" ; lib:borrowedAt \""+at+"\"^^xsd:dateTime"+(back==null?"":" ; lib:returnedAt \""+back+"\"^^xsd:dateTime")+" .\n";}
  static String pet(String id,String o,String nm,String t){return "d:"+id+" a pc:Pet ; pc:owner d:"+o+" ; pc:petName \""+nm+"\" ; pc:petType d:"+t+" ; pc:birthDate \"2020-01-01\"^^xsd:date .\n";}
  static String R=person("ann")+person("ben")+person("cat")+"d:u-lib a lib:Account ; lib:username \"lib\" ; lib:role lib:librarianRole .\nd:u-none a lib:Account ; lib:username \"none\" ; lib:role lib:memberRole .\n"
    +book("A",5)+book("B",5)+book("C",5)+book("E",5)
    +loan("own","ann","A","2026-12-01T10:00:00",null)+loan("own2","ann","B","2026-12-02T10:00:00",null)+loan("old","ann","C","2026-11-01T10:00:00","2026-11-05T10:00:00")
    +loan("other","ben","A","2026-12-01T11:00:00",null)+loan("today","ben","B","2026-12-20T08:00:00",null)+loan("night","ben","C","2026-12-19T23:59:00",null)
    +loan("c1","cat","A","2026-12-03T11:00:00",null)+loan("c2","cat","B","2026-12-03T11:00:00",null)+loan("c3","cat","C","2026-12-03T11:00:00",null);
  static String P="d:cat a pc:PetType ; pc:typeName \"cat\" . d:dog a pc:PetType ; pc:typeName \"dog\" .\n d:none a pc:Owner ; pc:name \"None\" . d:one a pc:Owner ; pc:name \"One\" . d:three a pc:Owner ; pc:name \"Three\" . d:four a pc:Owner ; pc:name \"Four\" .\n"
    +pet("p1","one","Leo","cat")+pet("t1","three","A","cat")+pet("t2","three","B","cat")+pet("t3","three","C","cat")+pet("f1","four","A","cat")+pet("f2","four","B","cat")+pet("f3","four","C","cat")+pet("f4","four","D","cat");
  static String act(Engine e,Knowledge k,String action,String who,String target,Map<String,RDFNode> in){
    try{var o=e.act(n(action),who==null?null:d(who),d(target),null,in,NOW); return o.status()+"|"+String.join(" / ",o.messages())+(o.errors().isEmpty()?"":" "+o.errors());}
    catch(Engine.Denied x){return "DENIED|"+x.getMessage();}catch(Engine.NotFound x){return "NOT_FOUND|";}catch(Engine.PreconditionFailed x){return "PRECONDITION_FAILED|";}
    catch(Throwable x){return "ERROR|"+x.getClass().getSimpleName()+": "+String.valueOf(x.getMessage()).lines().findFirst().orElse("");}}
  static String N; static void out(String t,boolean ok,String x){System.out.println(N+"\t"+t+"\t"+(ok?"pass":"FAIL")+"\t"+x.replace("\n"," "));}
  static Map<String,RDFNode> in(String name,String date,String type){var m=new HashMap<String,RDFNode>(); if(name!=null)m.put("petName",ResourceFactory.createStringLiteral(name)); if(date!=null)m.put("birthDate",ResourceFactory.createTypedLiteral(date,XSDDatatype.XSDdate)); if(type!=null)m.put("petType",d(type)); return m;}
  public static void main(String[] a){ System.setErr(new PrintStream(OutputStream.nullOutputStream()));
    for(int i=1;i<a.length;i++){ boolean r=a[i].startsWith("R:"); ns=r?"https://example.org/book-library#":"https://example.org/pet-clinic#"; N=a[i].substring(2).split("=")[0]; var act=r?"ReturnBook":"AddPet";
      var fs=new ArrayList<Path>(List.of(Path.of(a[0]))); for(var f:a[i].split("=")[1].split(",")) fs.add(Path.of(f)); var data=r?R:P; Knowledge k;
      try{k=Knowledge.load(fs.toArray(Path[]::new)); k.action(n(act)); new Engine(k,read(data)).derived();}catch(Throwable t){out("LOAD",false,t.getClass().getSimpleName()+": "+t.getMessage()); continue;}
      out("LOAD",true,"sign-in="+k.accountClass().isPresent());
      var v=new Engine(k,read(data)).violations(); out("b00_correct_data",v.isEmpty(),v.toString());
      if(r){ String[][] ts={{"b01_own_loan","u-ann","own","DONE"},{"b02_returned_already","u-ann","old","no"},{"b03_loan_of_other","u-ann","other","no"},{"b04_librarian","u-lib","own","DENIED"},{"b05_no_member_record","u-none","own","no"},
          {"b06_same_day","u-ben","today","REFUSED"},{"b07_after_one_night","u-ben","night","DONE"},{"b08_unknown_loan","u-ann","zzz","NOT_FOUND"},{"b09_with_three_loans","u-cat","c1","DONE"}};
        for(var t:ts){var e=new Engine(k,read(data)); var x=act(e,k,act,t[1],t[2],Map.of()); boolean same=e.data().isIsomorphicWith(read(data)); out(t[0],t[3].equals("no")?!x.startsWith("DONE")&&!x.startsWith("ERROR")&&same:x.startsWith(t[3]+"|")&&(t[3].equals("DONE")||same),x);}
        var e=new Engine(k,read(data)); act(e,k,act,"u-ann","own",Map.of()); var want=read(data+"d:own lib:returnedAt \"2026-12-20T09:00:00\"^^xsd:dateTime ."); out("b10_only_the_time_is_added",e.data().isIsomorphicWith(want),"diff "+e.data().difference(want).size()+"/"+want.difference(e.data()).size());
        var c=e.derived().getProperty(d("A"),p("availableCopies")); out("b11_one_copy_more",c!=null&&c.getInt()==3,""+c);
        var x=act(e,k,act,"u-ann","own",Map.of()); out("b12_twice",!x.startsWith("DONE"),x);
      } else { String who=k.accountClass().isPresent()?"nobody":null;
        Object[][] ts={{"b01_add","none",in("Tom","2024-05-01","cat"),"DONE"},{"b02_no_name","none",in(null,"2024-05-01","cat"),"REFUSED"},{"b03_no_date","none",in("Tom",null,"cat"),"REFUSED"},{"b04_no_type","none",in("Tom","2024-05-01",null),"REFUSED"},
          {"b05_future","none",in("Tom","2026-12-21","cat"),"REFUSED"},{"b06_today","none",in("Tom","2026-12-20","cat"),"DONE"},{"b07_same_name_other_case","one",in("LEO","2024-05-01","cat"),"REFUSED"},{"b08_same_name_other_type","one",in("Leo","2024-05-01","dog"),"DONE"},
          {"b09_same_name_other_owner","none",in("Leo","2024-05-01","cat"),"DONE"},{"b10_fourth_pet","three",in("Tom","2024-05-01","cat"),"DONE"},{"b11_fifth_pet","four",in("Tom","2024-05-01","cat"),"REFUSED"},{"b12_unknown_owner","zzz",in("Tom","2024-05-01","cat"),"NOT_FOUND"},{"b13_unknown_type","none",in("Tom","2024-05-01","fish"),"REFUSED"}};
        for(var t:ts){var e=new Engine(k,read(data)); @SuppressWarnings("unchecked") var x=act(e,k,act,who,(String)t[1],(Map<String,RDFNode>)t[2]); boolean same=e.data().isIsomorphicWith(read(data)); out((String)t[0],x.startsWith(t[3]+"|")&&(t[3].equals("DONE")||same),x);}
        var e=new Engine(k,read(data)); act(e,k,act,who,"none",in("Tom","2024-05-01","cat")); var want=read(data+"d:new a pc:Pet ; pc:owner d:none ; pc:petName \"Tom\" ; pc:petType d:cat ; pc:birthDate \"2024-05-01\"^^xsd:date ."); 
        var df=e.data().difference(read(data)); out("b14_the_pet_is_right",df.size()==5&&want.size()==e.data().size()&&df.listStatements().toList().stream().allMatch(s->want.contains(d("new"),s.getPredicate(),s.getObject())),"new="+df.size());
      } } } }
