import java.io.*; import java.nio.file.*; import java.time.*; import java.util.*;
import org.apache.jena.rdf.model.*; import org.apache.jena.riot.*; import org.apache.jena.vocabulary.RDF;
import org.softwarethatknows.app.core.*;

// args: vocabulary, then for each model: name=file[,file]. Prints name TAB test TAB pass/fail TAB detail.
public class BorrowBook {
  static final String L="https://example.org/book-library#", D="https://example.org/data#";
  static final LocalDateTime NOW=LocalDateTime.of(2026,12,20,9,0);
  static final String P="@prefix d: <"+D+"> . @prefix lib: <"+L+"> . @prefix xsd: <http://www.w3.org/2001/XMLSchema#> .\n";
  static Resource l(String n){return ResourceFactory.createResource(L+n);} static Resource d(String n){return ResourceFactory.createResource(D+n);}
  static Property p(String n){return ResourceFactory.createProperty(L,n);}
  static String person(String n){return "d:u-"+n+" a lib:Account ; lib:username \""+n+"\" ; lib:role lib:memberRole . d:m-"+n+" a lib:Member ; lib:name \""+n+"\" ; lib:account d:u-"+n+" .\n";}
  static int c=0;
  static String loan(String m,String b,boolean returned){return "d:l"+(++c)+" a lib:Loan ; lib:member d:m-"+m+" ; lib:book d:"+b+" ; lib:borrowedAt \"2026-10-0"+(1+c%9)+"T10:00:00\"^^xsd:dateTime"+(returned?" ; lib:returnedAt \"2026-11-01T10:00:00\"^^xsd:dateTime":"")+" .\n";}
  static String book(String n,String t,int k){return "d:"+n+" a lib:Book ; lib:title \""+t+"\" ; lib:copies "+k+" .\n";}
  static Model data(){
    var s=new StringBuilder(P);
    s.append("d:u-lib a lib:Account ; lib:username \"lib\" ; lib:role lib:librarianRole .\n d:u-none a lib:Account ; lib:username \"none\" ; lib:role lib:memberRole .\n");
    for(var n:List.of("zero","two","three","past","other","other2")) s.append(person(n));
    s.append(book("many","Emma",9)).append(book("two1","Dune",2)).append(book("single","Ulysses",1)).append(book("low","Persuasion",3)).append(book("edge","Middlemarch",3))
     .append(book("ed1","Hamlet",5)).append(book("ed2","Hamlet",5)).append(book("x1","X One",9)).append(book("x2","X Two",9)).append(book("x3","X Three",9));
    s.append(loan("other","low",false)).append(loan("other2","low",false));      // low: 3 copies, 2 out, 1 left
    s.append(loan("other","edge",false));                                          // edge: 3 copies, 1 out, 2 left
    s.append(loan("two","ed1",false)).append(loan("two","x1",false));              // two active loans
    for(var b:List.of("x1","x2","x3")) s.append(loan("three",b,false));
    for(var b:List.of("ed1","ed2","x1","x2","many")) s.append(loan("past",b,true)); // five returned loans
    s.append(loan("other2","ed1",false));
    var m=ModelFactory.createDefaultModel(); RDFParser.fromString(s.toString(),Lang.TURTLE).parse(m.getGraph()); return m;
  }
  static String kind(Engine e,String who,String b){
    try{var o=e.act(l("BorrowBook"),d("u-"+who),d(b),null,Map.of(),NOW); return o.status()+"|"+String.join(" / ",o.messages());}
    catch(Engine.Denied x){return "DENIED|";}catch(Engine.NotFound x){return "NOT_FOUND|";}catch(Engine.PreconditionFailed x){return "PRECONDITION_FAILED|";}
    catch(RuntimeException x){return "ERROR|"+x.getClass().getSimpleName()+": "+String.valueOf(x.getMessage()).lines().findFirst().orElse("");}
  }
  static void out(String n,String t,boolean ok,String detail){System.out.println(n+"\t"+t+"\t"+(ok?"pass":"FAIL")+"\t"+detail);}
  public static void main(String[] a){
    var real=System.err; System.setErr(new PrintStream(OutputStream.nullOutputStream()));
    for(int i=1;i<a.length;i++){
      var n=a[i].split("=")[0]; var files=new ArrayList<Path>(List.of(Path.of(a[0]))); for(var f:a[i].split("=")[1].split(",")) files.add(Path.of(f));
      Knowledge k; try{k=Knowledge.load(files.toArray(Path[]::new)); k.action(l("BorrowBook")); new Engine(k,data()).derived();}catch(Throwable t){out(n,"LOAD",false,t.getClass().getSimpleName()+": "+String.valueOf(t.getMessage()).replace("\n"," ")); continue;}
      out(n,"LOAD",true,"");
      var start=new Engine(k,data()).violations(); out(n,"b00_correct_data_has_no_violation",start.isEmpty(),start.toString().replace("\n"," "));
      String[][] ts={ // test, who, book, status
        {"b01_borrow","zero","many","DONE"},{"b02_two_left_is_enough","zero","edge","DONE"},{"b03_two_copies","zero","two1","DONE"},
        {"b04_one_left_refused","zero","low","REFUSED"},{"b05_single_copy_refused","zero","single","REFUSED"},
        {"b06_same_book_refused","two","ed1","REFUSED"},{"b07_other_edition_refused","two","ed2","REFUSED"},
        {"b08_third_loan","two","many","DONE"},{"b09_fourth_loan_refused","three","many","REFUSED"},
        {"b10_returned_loans_do_not_count","past","ed1","DONE"},{"b11_loans_of_others_do_not_count","zero","ed1","DONE"},
        {"b12_librarian_denied","lib","many","DENIED"},{"b13_no_member_record_is_an_error","none","many","PRECONDITION_FAILED"},{"b14_unknown_book","zero","nothing","NOT_FOUND"}};
      for(var t:ts){var e=new Engine(k,data()); var before=e.data().size(); var r=kind(e,t[1],t[2]); var ok=r.startsWith(t[3]+"|")&&(t[3].equals("DONE")||e.data().size()==before); out(n,t[0],ok,r);}
      { var e=new Engine(k,data()); kind(e,"zero","many"); var m=e.data();
        var ls=m.listSubjectsWithProperty(p("member"),d("m-zero")).toList(); var g=ls.size()==1; var det="loans="+ls.size();
        if(g){var x=ls.get(0); g=x.hasProperty(RDF.type,l("Loan"))&&x.hasProperty(p("book"),d("many"))&&x.hasProperty(p("borrowedAt"))&&x.getProperty(p("borrowedAt")).getString().equals("2026-12-20T09:00:00")&&!x.hasProperty(p("returnedAt"))&&x.listProperties().toList().size()==4; det=x.listProperties().toList().toString();}
        out(n,"b15_the_loan_is_right",g,det);
        var av=e.derived().getProperty(d("many"),p("availableCopies")); out(n,"b16_one_copy_less",av!=null&&av.getInt()==8,String.valueOf(av)); }
      { var e=new Engine(k,data()); kind(e,"zero","many"); kind(e,"zero","x1"); kind(e,"zero","x2"); var r=kind(e,"zero","x3"); out(n,"b17_four_in_a_row",r.startsWith("REFUSED|"),r);}
      String[][] ms={{"t1_confirmation","zero","many","DONE|You borrowed Emma."},{"t2_last_copy","zero","low","REFUSED|The last copy of Persuasion stays in the library."},
        {"t3_same_title","two","ed2","REFUSED|You already have Hamlet at home."},{"t4_limit","three","many","REFUSED|You have three books at home. Return one before you borrow another."}};
      for(var t:ms){var r=kind(new Engine(k,data()),t[1],t[2]); out(n,t[0],r.equals(t[3]),r);}
      // Not scored: is each rule true of the data itself, not only of the action?
      String[][] vs={{"i1_limit",loan("three","many",false)},{"i2_title",loan("two","ed2",false)},{"i3_copy",loan("zero","single",false)}};
      for(var t:vs){var m=data(); RDFParser.fromString(P+t[1],Lang.TURTLE).parse(m.getGraph()); boolean v; try{v=!new Engine(k,m).violations().isEmpty();}catch(RuntimeException x){v=false;} out(n,t[0],v,"");}
      // Added after the reports of the agents, not scored: two broken rules at once, and a title in other case.
      { var m=data(); RDFParser.fromString(P+book("solo","X One",1)+book("caps","hAMLET",5),Lang.TURTLE).parse(m.getGraph());
        out(n,"p1_two_rules_broken",true,kind(new Engine(k,m),"three","solo")); out(n,"p2_title_in_other_case",true,kind(new Engine(k,m),"two","caps")); }
      // size: statements that the author wrote (the last file)
      var own=ModelFactory.createDefaultModel(); RDFDataMgr.read(own,files.get(files.size()-1).toString()); out(n,"size",true,""+own.size());
    }
  }
}
