import java.nio.file.*; import java.time.*; import java.util.*; import java.util.stream.*; import org.apache.jena.rdf.model.*; import org.softwarethatknows.app.core.*;
/** Runs each scenario on the reference engine and compares it with what a person expects. args: vocabulary model data scenarios expected */
public class Compare { public static void main(String[] a) throws Exception {
  var want=new LinkedHashMap<String,List<String>>(); var req=new HashMap<String,String>(); String now=null; for(var l:Files.readAllLines(Path.of(a[4]))){ if(l.startsWith("    ")) want.get(now).add(l.strip()); else { now=l.split("\t")[0]; req.put(now,l.split("\t")[1]); want.put(now,new ArrayList<>()); } }
  var k=Knowledge.load(Path.of(a[0]),Path.of(a[1])); var data=Rdf.read(List.of(a[2])); var all=Rdf.read(List.of(a[3])); int ok=0; var got=new HashMap<String,List<String>>();
  for(var n:want.keySet()){ List<String> lines; try{ var one=ModelFactory.createDefaultModel().add(all); var typ=one.createResource("https://example.org/scenario#Scenario"); for(var s:one.listSubjectsWithProperty(org.apache.jena.vocabulary.RDF.type,typ).toList()) if(!s.getLocalName().equals(n)) s.removeProperties();
      var s=Scenarios.load(k,one).stream().filter(x->x.iri().getLocalName().equals(n)).findFirst().get(); lines=Scenarios.text(s,Scenarios.run(k,data,s,LocalDateTime.of(2026,12,20,9,0))).lines().skip(1).filter(l->l.startsWith("    ")&&!l.matches("    [a-z]\\w*: .*")).map(String::strip).toList(); }catch(RuntimeException e){ lines=List.of("ERROR "+e); }
    boolean same=lines.equals(want.get(n)); if(same) ok++; System.out.println((same?"pass ":"FAIL ")+req.get(n)+" "+n); if(!same){ System.out.println("     expected "+want.get(n)+"\n     got      "+lines); } }
  System.out.println(ok+" of "+want.size()); } }
