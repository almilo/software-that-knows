import java.nio.file.*; import java.util.*; import java.util.stream.*;
import org.apache.jena.rdf.model.*; import org.apache.jena.riot.*; import org.apache.jena.vocabulary.*;

/** Domain model -> the queries of its rules (SHACL), and the whole model as text. One method reads a rule and gives both.
 *  args: rules out.ttl in.ttl... | text out.md in.ttl... | hidden in.ttl... (the statements that the text does not show) */
public class Rules {
  static final String RUL="https://example.org/rules#", ACT="https://example.org/activity#", SH="http://www.w3.org/ns/shacl#", PROV="http://www.w3.org/ns/prov#";
  static Model in;
  static class Gap extends RuntimeException { Gap(String m){super(m);} }
  static Property p(String ns,String n){ return ResourceFactory.createProperty(ns,n); }
  static Property rul(String n){return p(RUL,n);} static Property act(String n){return p(ACT,n);} static Property sh(String n){return p(SH,n);}
  static boolean has(Resource r,String n){ return r.hasProperty(rul(n)); }
  static List<RDFNode> all(Resource r,Property p){ return r.listProperties(p).toList().stream().map(Statement::getObject).sorted(Comparator.comparing(RDFNode::toString)).toList(); }
  static RDFNode get(Resource r,Property p){ var v=all(r,p); if(v.size()!=1) throw new Gap(r.getLocalName()+" has "+v.size()+" values of "+p.getLocalName()); return v.get(0); }
  static Resource res(Resource r,String n){ return get(r,rul(n)).asResource(); }
  static String i(RDFNode r){ return "<"+r.asResource().getURI()+">"; }
  static String q(String s){ return "\""+s.replace("\\","\\\\").replace("\"","\\\"").replace("\n","\\n")+"\""; }
  static List<Resource> list(RDFNode l){ return l.as(RDFList.class).asJavaList().stream().map(RDFNode::asResource).toList(); }
  static List<Resource> path(Resource r){ return r.isAnon()?list(r):List.of(r); }

  // --- What the model says about a value or a kind of thing
  static List<Resource> values(Resource kind){ return in.listSubjectsWithProperty(sh("targetClass"),kind).toList().stream().flatMap(s->all(s,sh("property")).stream()).map(RDFNode::asResource)
    .sorted(Comparator.comparing((Resource v)->v.hasProperty(sh("order"))?v.getProperty(sh("order")).getInt():999).thenComparing(v->get(v,sh("path")).toString())).toList(); }
  static List<Resource> kinds(){ return in.listObjectsOfProperty(sh("targetClass")).toList().stream().map(RDFNode::asResource).sorted(Comparator.comparing(Resource::getURI)).toList(); }
  static Resource value(Resource kind,Resource path){ return values(kind).stream().filter(v->get(v,sh("path")).equals(path)).findFirst().orElseThrow(()->new Gap(kind.getLocalName()+" has no "+path.getLocalName())); }
  static Resource owner(Resource path){ var k=kinds().stream().filter(c->values(c).stream().anyMatch(v->get(v,sh("path")).equals(path))).toList(); if(k.size()!=1) throw new Gap(path.getLocalName()+" is a value of "+k.size()+" kinds of thing"); return k.get(0); }
  static Optional<Resource> type(Resource kind,Resource path){ var v=value(kind,path); return v.hasProperty(sh("class"))?Optional.of(get(v,sh("class")).asResource()):Optional.empty(); }
  static boolean isText(Resource kind,Resource path){ return value(kind,path).hasProperty(sh("datatype"),XSD.xstring); }
  static Resource timed(Resource kind,String ns,String what){ var t=values(kind).stream().map(v->get(v,sh("path")).asResource()).filter(x->in.contains(x,RDFS.subPropertyOf,p(ns,what))).toList(); if(t.size()!=1) throw new Gap(kind.getLocalName()+" has "+t.size()+" values for "+what); return t.get(0); }
  static Resource end(Resource kind){ var t=values(kind).stream().map(v->get(v,sh("path")).asResource()).filter(x->in.contains(x,RDFS.subPropertyOf,p(PROV,"invalidatedAtTime"))).toList(); if(t.size()!=1) throw new Gap(kind.getLocalName()+" has "+t.size()+" end times"); return t.get(0); }

  // --- Words
  static String label(Resource r){ if(!r.hasProperty(RDFS.label)) throw new Gap(r.getLocalName()+" has no label"); return r.getProperty(RDFS.label).getString(); }
  static String noun(Resource kind){ return label(kind).toLowerCase(); }
  static String a(Resource kind){ var n=noun(kind); return ("aeiou".indexOf(n.charAt(0))>=0?"an ":"a ")+n; }
  static String many(Resource kind){ var n=noun(kind); return n.matches(".*[^aeiou]y")?n.substring(0,n.length()-1)+"ies":n.matches(".*(s|x|ch|sh)")?n+"es":n+"s"; }
  static String cap(String s){ return s.substring(0,1).toUpperCase()+s.substring(1); }
  static String name(Resource kind,Resource path){ return "**"+get(value(kind,path),sh("name")).asLiteral().getString()+"**"; }
  static String and(List<String> l){ return l.size()<2?String.join("",l):String.join(", ",l.subList(0,l.size()-1))+" and "+l.get(l.size()-1); }
  static String state(Resource s,Property which,Resource kind,boolean plural){ if(!s.hasProperty(which)) return ""; var w=get(s,which).asResource().getLocalName(); if(w.equals("StillAhead")){ timed(kind,ACT,"takesPlaceAt"); return " that "+(plural?"take":"takes")+" place later"; } var word=get(value(kind,end(kind)),sh("name")).asLiteral().getString().toLowerCase();
    return " that "+(plural?"are ":"is ")+switch(w){ case "Ongoing"->"not "; case "Ended"->""; default->throw new Gap("no rule for act:"+w); }+word; }

  // --- A rule: its thing, its query, its sentence
  record Rule(Resource kind,String query,String sentence) {}
  static String inState(Resource r,Resource kind,String x,String time){ if(!has(r,"which")) return ""; var t=x+" "+i(end(kind))+" "+time; return switch(res(r,"which").getLocalName()){ case "Ongoing"->" FILTER NOT EXISTS { "+t+" }"; case "Ended"->" "+t+" ."; default->throw new Gap("no rule for "+res(r,"which")); }; }
  /** The variables of a message: how a person knows the thing or, without that, the things that it links to. A name that two of them have is left out. */
  static Map<String,String> known(Resource kind){ var m=new TreeMap<String,String>(); var twice=new HashSet<String>();
    if(kind.hasProperty(act("knownBy"))) for(var k:list(get(kind,act("knownBy")))) m.put(k.getLocalName(),i(k));
    else for(var v:values(kind)){ var link=get(v,sh("path")).asResource(); type(kind,link).filter(t->t.hasProperty(act("knownBy"))).ifPresent(t->{ for(var k:list(get(t,act("knownBy")))) if(m.put(k.getLocalName(),i(link)+"/"+i(k))!=null) twice.add(k.getLocalName()); }); }
    m.keySet().removeAll(twice); return m; }
  static String vars(Map<String,String> m){ return m.keySet().stream().map(v->" ?"+v).collect(Collectors.joining()); }
  static String where(Map<String,String> m){ return m.entrySet().stream().map(e->" $this "+e.getValue()+" ?"+e.getKey()+" .").collect(Collectors.joining()); }

  /** A value of a thing, or of a thing that it links to: its query path and its words. */
  record Way(Resource kind,Resource last,String path,String words) {}
  static Way way(Resource kind,Resource x){ var steps=path(x); var at=kind; for(var s:steps.subList(0,steps.size()-1)) at=type(at,s).orElseThrow(()->new Gap(s.getLocalName()+" is not a link")); var last=steps.get(steps.size()-1);
    return new Way(at,last,steps.stream().map(Rules::i).collect(Collectors.joining("/")),name(at,last)+(steps.size()>1?" of the "+noun(at):"")); }
  static String duration(int minutes){ return minutes%60!=0?minutes+" minutes":minutes==60?"1 hour":minutes/60+" hours"; }
  static String minutes(String x){ return "STRDT(CONCAT(\"PT\", STR("+x+"), \"M\"), <"+XSD.dayTimeDuration.getURI()+">)"; }
  /** A term that the form of a rule does not use would be lost without a word. */
  static void only(Resource r,String... terms){ for(var s:r.listProperties().toList()) if(s.getPredicate().getNameSpace().equals(RUL)&&!Set.of(terms).contains(s.getPredicate().getLocalName())) throw new Gap(r.getLocalName()+": rul:"+s.getPredicate().getLocalName()+" has no meaning in this rule"); }

  static Rule rule(Resource r){
    if(has(r,"neverOverlap")){ only(r,"neverOverlap","per"); var kind=res(r,"neverOverlap"); var start=timed(kind,ACT,"takesPlaceAt"); var length=timed(kind,ACT,"takesMinutes"); var k=known(kind); k.remove("start"); k.remove("minutes"); var own=new StringBuilder(); var other=new StringBuilder(); var words=new ArrayList<String>(); int j=0;
      for(var x:list(get(r,rul("per")))){ var w=way(kind,x); own.append(" $this "+w.path+" ?v"+j+" ."); other.append(" ?other "+w.path+" ?v"+j+++" ."); words.add("the same "+w.words); }
      return new Rule(kind,"SELECT $this"+vars(k)+" WHERE {"+own+" $this "+i(start)+" ?start ; "+i(length)+" ?minutes ."+other+" ?other "+i(start)+" ?otherStart ; "+i(length)+" ?otherMinutes ."+where(k)+" FILTER (?other != $this) FILTER (?start < ?otherStart + "+minutes("?otherMinutes")+") FILTER (?otherStart < ?start + "+minutes("?minutes")+") }",
        "Two "+many(kind)+" with "+and(words)+" never take place at the same time, also not in part."); }
    if(has(r,"atMost")&&has(r,"stillAhead")){ only(r,"atMost","of","per","which","stillAhead"); var kind=res(r,"of"); int n=get(r,rul("atMost")).asLiteral().getInt(); var per=list(get(r,rul("per"))); if(per.size()!=1||per.get(0).isAnon()||type(kind,per.get(0)).isEmpty()) throw new Gap(r.getLocalName()+": rul:stillAhead needs one link in rul:per");
      var link=res(r,"stillAhead"); var to=type(kind,link).orElseThrow(()->new Gap(link.getLocalName()+" is not a link")); var time=timed(to,ACT,"takesPlaceAt"); var begin=i(timed(kind,PROV,"generatedAtTime")); var by=i(per.get(0));
      return new Rule(kind,"SELECT $this WHERE { $this "+by+" ?v0 ; "+begin+" ?at . ?one "+by+" ?v0 ; "+begin+" ?begun ; "+i(link)+"/"+i(time)+" ?ahead . FILTER (?begun <= ?at) FILTER (?ahead > ?at)"+inState(r,kind,"$this","?time")+inState(r,kind,"?one","?oneTime")+" } GROUP BY $this HAVING (COUNT(?one) > "+n+")",
        "When "+a(kind)+" begins, "+a(type(kind,per.get(0)).get())+" has at most "+n+" "+(n==1?noun(kind):many(kind))+state(r,rul("which"),kind,n!=1)+(has(r,"which")?" and":" that")+" are for "+a(to)+" that takes place later. The new one counts too."); }
    if(has(r,"atMost")){ only(r,"atMost","of","per","which","anyCase"); var kind=res(r,"of"); var per=list(get(r,rul("per"))); int n=get(r,rul("atMost")).asLiteral().getInt(); boolean any=has(r,"anyCase")&&get(r,rul("anyCase")).asLiteral().getBoolean();
      var number="at most "+n+" "+(n==1?noun(kind):many(kind))+state(r,rul("which"),kind,n!=1);
      if(per.size()==1&&!per.get(0).isAnon()&&type(kind,per.get(0)).isPresent()){ if(any) throw new Gap(r.getLocalName()+": anyCase is for texts"); var t=type(kind,per.get(0)).get();
        // No variables for a message: the stacks group by $this only.
        return new Rule(t,"SELECT $this WHERE { ?one "+i(per.get(0))+" $this ."+inState(r,kind,"?one","?time")+" } GROUP BY $this HAVING (COUNT(?one) > "+n+")",cap(a(t))+" has "+number+"."); }
      if(n!=1) throw new Gap(r.getLocalName()+": a limit over 1 for several values has no rule");
      var k=known(kind); var own=new StringBuilder(); var other=new StringBuilder(); var words=new ArrayList<String>(); var texts=0; int j=0;
      for(var x:per){ var steps=path(x); var at=kind; for(var s:steps.subList(0,steps.size()-1)) at=type(at,s).orElseThrow(()->new Gap(s.getLocalName()+" is not a link")); var last=steps.get(steps.size()-1); boolean text=isText(at,last); if(text) texts++;
        var path=steps.stream().map(Rules::i).collect(Collectors.joining("/")); var v="?v"+j++; own.append(" $this "+path+" "+v+" .");
        if(type(at,last).isEmpty()&&steps.size()==1) k.put(last.getLocalName(),path);
        if(any&&text){ other.append(" ?other "+path+" "+v+"b . FILTER (LCASE("+v+"b) = LCASE("+v+"))"); } else other.append(" ?other "+path+" "+v+" .");
        words.add("the same "+name(at,last)+(steps.size()>1?" of the "+noun(at):"")); }
      if(any&&texts==0) throw new Gap(r.getLocalName()+": anyCase is for texts");
      return new Rule(kind,"SELECT $this"+vars(k)+" WHERE {"+own+other+" FILTER (?other != $this)"+inState(r,kind,"$this","?time")+inState(r,kind,"?other","?otherTime")+where(k)+" }","For "+and(words)+", there is "+number+"."+(any?" Upper and lower case make no difference.":"")); }
    if(has(r,"value")){ only(r,"value","atLeast","notBefore","laterDayThan","before","byMinutes"); var v=res(r,"value"); var kind=owner(v); var k=known(kind); var subject=name(kind,v)+" of "+a(kind);
      var forms=Stream.of("atLeast","notBefore","laterDayThan","before").filter(f->has(r,f)).toList(); if(forms.size()!=1) throw new Gap(r.getLocalName()+" has "+forms.size()+" conditions");
      if(forms.get(0).equals("atLeast")){ if(has(r,"byMinutes")) throw new Gap(r.getLocalName()+": rul:byMinutes has no meaning in this rule"); int n=get(r,rul("atLeast")).asLiteral().getInt(); return new Rule(kind,"SELECT $this"+vars(k)+" WHERE { $this "+i(v)+" ?value ."+where(k)+" FILTER (?value < "+n+") }",subject+" is "+n+" or more."); }
      var o=way(kind,res(r,forms.get(0))); var form=forms.get(0); int by=has(r,"byMinutes")?get(r,rul("byMinutes")).asLiteral().getInt():0; if(by<0||by>0&&form.equals("laterDayThan")) throw new Gap(r.getLocalName()+": rul:byMinutes has no meaning in this rule"); var length="\"PT"+by+"M\"^^<"+XSD.dayTimeDuration.getURI()+">";
      var wrong=switch(form){ case "laterDayThan"->"SUBSTR(STR(?value), 1, 10) <= SUBSTR(STR(?limit), 1, 10)"; case "notBefore"->by==0?"?value < ?limit":"?value < ?limit + "+length; default->by==0?"?value >= ?limit":"?value > ?limit - "+length; };
      var words=switch(form){ case "laterDayThan"->" is on a later day than "; case "notBefore"->by==0?" is not before ":" is at least "+duration(by)+" after "; default->by==0?" is before ":" is at least "+duration(by)+" before "; };
      return new Rule(kind,"SELECT $this"+vars(k)+" WHERE { $this "+i(v)+" ?value ; "+o.path+" ?limit ."+where(k)+" FILTER ("+wrong+") }",
        subject+words+o.words+"."); }
    throw new Gap(r.getLocalName()+" has no form that Rules.java knows"); }

  static Rule calculation(Resource r){ var v=res(r,"calculates"); var kind=owner(v); var head="CONSTRUCT { $this "+i(v)+" ?result } WHERE { "; var subject=name(kind,v)+" of "+a(kind)+" is ";
    if(has(r,"joins")){ only(r,"calculates","joins"); var parts=list(get(r,rul("joins"))); var b=new StringBuilder(head); int j=0; var vs=new ArrayList<String>(); for(var x:parts){ value(kind,x); b.append("$this "+i(x)+" ?v"+j+" . "); vs.add("?v"+j++); }
      return new Rule(kind,b+"BIND (CONCAT("+String.join(", \" \", ",vs)+") AS ?result) }",subject+and(parts.stream().map(x->name(kind,x)).toList())+", with a space between them."); }
    only(r,"calculates","from","minusNumberOf","per","which"); var from=res(r,"from"); var what=res(r,"minusNumberOf"); var per=list(get(r,rul("per"))); if(per.size()!=1||!type(what,per.get(0)).equals(Optional.of(kind))) throw new Gap(r.getLocalName()+": per is not a link to "+kind.getLocalName());
    return new Rule(kind,head+"$this "+i(from)+" ?from . { SELECT (COUNT(?one) AS ?number) WHERE { ?one "+i(per.get(0))+" $this"+(has(r,"which")&&res(r,"which").getLocalName().equals("Ended")?" .":"")+inState(r,what,"?one","?time")+" } } BIND (?from - ?number AS ?result) }",
      subject+name(kind,from)+" minus the number of its "+many(what)+state(r,rul("which"),what,true)+"."); }
  static List<Resource> of(String ns,String type){ return in.listSubjectsWithProperty(RDF.type,in.createResource(ns+type)).toList().stream().sorted(Comparator.comparing(Resource::toString)).toList(); }

  static String shacl(){ var b=new StringBuilder("# Generated from the rules of the domain model. Do not edit.\n@prefix sh: <"+SH+"> .\n@prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .\n\n"); int n=1;
    for(var r:of(RUL,"Calculation")){ var c=calculation(r); b.append(i(shape(c.kind))+" sh:rule "+i(r)+" .\n"+i(r)+" a sh:SPARQLRule ; sh:order "+n+++" ;\n  rdfs:comment "+q(plain(c.sentence))+"@en ;\n  sh:construct "+q(c.query)+" .\n\n"); }
    for(var r:of(RUL,"Rule")){ var c=rule(r); b.append(i(shape(c.kind))+" sh:sparql "+i(r)+" .\n"+i(r)+" a sh:SPARQLConstraint ;\n  rdfs:comment "+q(plain(c.sentence))+"@en ;\n  sh:select "+q(c.query)+" .\n\n"); }
    return b.toString(); }
  static String plain(String s){ return s.replace("**",""); }
  static Resource shape(Resource kind){ var s=in.listSubjectsWithProperty(sh("targetClass"),kind).toList(); if(s.size()!=1) throw new Gap(kind.getLocalName()+" has "+s.size()+" shapes"); return s.get(0); }

  // --- The text
  static String sources(Resource r){ var s=all(r,p(PROV,"wasDerivedFrom")); return s.isEmpty()?"":" <sub>"+s.stream().map(x->x.asResource().getLocalName()).collect(Collectors.joining(", "))+"</sub>"; }
  static String number(Resource v,String n){ return v.getProperty(sh(n)).getLiteral().getLexicalForm(); }
  static String known(Resource kind,Resource v){ var s=new ArrayList<String>(); var path=get(v,sh("path")).asResource(); var types=Map.of("string","text","integer","whole number","dateTime","date and time","date","date");
    if(v.hasProperty(sh("class"))) s.add(a(get(v,sh("class")).asResource())); else { var t=get(v,sh("datatype")).asResource().getLocalName(); s.add(types.getOrDefault(t,t)); }
    boolean calc=in.contains(null,rul("calculates"),path); s.add(calc?"calculated":v.hasProperty(sh("minCount"))?"always there":"can be missing"); if(!v.hasProperty(sh("maxCount"))) s.add("can have several");
    if(v.hasProperty(sh("minLength"))) s.add("at least "+number(v,"minLength")+" character(s)"); if(v.hasProperty(sh("maxLength"))) s.add("at most "+number(v,"maxLength")+" characters");
    if(v.hasProperty(sh("minInclusive"))) s.add("not less than "+number(v,"minInclusive")); if(v.hasProperty(sh("maxInclusive"))) s.add("not more than "+number(v,"maxInclusive"));
    if(v.hasProperty(sh("pattern"))) s.add("has the form `"+number(v,"pattern").replace("|","\\|")+"`");
    if(in.contains(path,RDFS.subPropertyOf,p(PROV,"generatedAtTime"))) s.add("the time when the "+noun(kind)+" begins"); if(in.contains(path,RDFS.subPropertyOf,p(PROV,"invalidatedAtTime"))) s.add("the time when the "+noun(kind)+" ends");
    if(in.contains(path,RDFS.subPropertyOf,act("takesPlaceAt"))) s.add("the time when the "+noun(kind)+" takes place"); if(in.contains(path,RDFS.subPropertyOf,act("takesMinutes"))) s.add("how long the "+noun(kind)+" takes");
    if(in.contains(path,RDF.type,in.createResource(ACT+"NotAfterBegin"))) s.add("not after the day when the "+noun(kind)+" begins");
    return "- "+name(kind,path)+": "+String.join(", ",s)+"."+all(v,sh("description")).stream().map(d->" *"+d.asLiteral().getString()+"*").collect(Collectors.joining())+sources(v)+"\n"; }
  static String text(){ var b=new StringBuilder("# The domain in words\n\nGenerated from the domain model. Do not edit.\n"); var by=new TreeMap<String,List<String>>();
    for(var r:of(RUL,"Rule")){ var c=rule(r); by.computeIfAbsent(c.kind.getURI(),x->new ArrayList<>()).add("- "+c.sentence+sources(r)+"\n"); }
    var hand=new ArrayList<Resource>(of(SH,"SPARQLConstraint")); hand.addAll(of(SH,"SPARQLRule"));
    for(var r:hand){ var s=in.listSubjectsWithProperty(sh("sparql"),r).toList(); if(s.isEmpty()) s=in.listSubjectsWithProperty(sh("rule"),r).toList(); if(s.size()!=1) throw new Gap(r+" belongs to "+s.size()+" shapes");
      by.computeIfAbsent(get(s.get(0),sh("targetClass")).toString(),x->new ArrayList<>()).add("- ⚠️ "+(r.hasProperty(RDFS.comment)?r.getProperty(RDFS.comment).getString():"(no text)")+sources(r)+" **A person wrote this query. Nothing checks that the sentence says the same:**\n\n  ```sparql\n"+get(r,r.hasProperty(sh("select"))?sh("select"):sh("construct")).asLiteral().getString().strip().indent(2)+"  ```\n"); }
    for(var k:kinds()){ b.append("\n## "+label(k)+"\n\n"); for(var o:all(k,OWL.disjointWith)) b.append("Nobody is "+a(k)+" and "+a(o.asResource())+" at the same time.\n\n");
      for(var v:values(k)) b.append(known(k,v));
      if(k.hasProperty(act("knownBy"))) b.append("\nA person knows "+a(k)+" by "+and(list(get(k,act("knownBy"))).stream().map(x->name(k,x)).toList())+". ");
      if(k.hasProperty(OWL.hasKey)) b.append("Two "+many(k)+" never have the same "+and(list(get(k,OWL.hasKey)).stream().map(x->name(k,x)).toList())+".");
      var calc=of(RUL,"Calculation").stream().filter(r->calculation(r).kind.equals(k)).toList(); if(!calc.isEmpty()) b.append("\n\n"); for(var r:calc) b.append(calculation(r).sentence+sources(r)+"\n");
      if(by.containsKey(k.getURI())){ b.append("\n\n**Always true:**\n\n"); by.get(k.getURI()).forEach(b::append); } }
    var others=in.listSubjectsWithProperty(RDF.type,OWL.Class).toList().stream().filter(c->c.isURIResource()&&!kinds().contains(c)&&!c.hasProperty(RDFS.subClassOf,in.createResource(ACT+"Activity"))).sorted(Comparator.comparing(Resource::getURI)).toList();
    for(var o:others){ b.append("\n## "+label(o)+"\n\nThe model says nothing more about "+a(o)+".\n"); for(var d:all(o,OWL.disjointWith)) b.append("\nNobody is "+a(o)+" and "+a(d.asResource())+" at the same time.\n"); }
    b.append("\n## What people do\n");
    for(var x:in.listSubjectsWithProperty(RDFS.subClassOf,in.createResource(ACT+"Activity")).toList().stream().sorted(Comparator.comparing(Resource::getURI)).toList()){ var kind=x.hasProperty(act("object"))?get(x,act("object")).asResource():null; b.append("\n**"+label(x)+"**"+sources(x)+"\n\n");
      var who=cap(all(x,act("performer")).stream().map(w->a(w.asResource())).collect(Collectors.joining(" or "))); if(who.isEmpty()) throw new Gap(x.getLocalName()+" has no performer");
      boolean look=Stream.of("begins","ends","changes").noneMatch(n->x.hasProperty(act(n)));
      if(kind==null&&!x.hasProperty(act("begins"))) throw new Gap(x.getLocalName()+" has no object and begins nothing");
      b.append(kind==null?"- "+who+" does this.\n":look?"- "+who+" looks at the "+many(kind)+state(x,act("objectIs"),kind,true)+". Nothing changes.\n":"- "+who+" does this to "+a(kind)+".\n");
      for(var o:all(x,act("performerIs"))) b.append("- Only the person who is "+name(kind,o.asResource())+" of the "+noun(kind)+" can do it.\n");
      for(var o:all(x,act("begins"))) b.append("- "+cap(a(o.asResource()))+" begins.\n"); for(var o:all(x,act("ends"))) b.append("- The "+noun(o.asResource())+" ends. It stays as history.\n");
      if(x.hasProperty(act("changes"))) b.append("- "+and(all(x,act("changes")).stream().map(o->name(kind,o.asResource())).toList())+" can change. The rest stays.\n"); }
    return b.toString().replaceAll("[ \t]+\n","\n").replaceAll("\n{3,}","\n\n"); }

  public static void main(String[] a) throws Exception { int from=a[0].equals("hidden")?1:2; in=ModelFactory.createDefaultModel(); for(int j=from;j<a.length;j++) RDFDataMgr.read(in,a[j]);
    try{ switch(a[0]){
      case "rules"->Files.writeString(Path.of(a[1]),shacl()); case "text"->Files.writeString(Path.of(a[1]),text());
      case "hidden"->{ var whole=text(); int n=0; for(var s:in.listStatements().toList()){ in.remove(s); boolean seen; try{ seen=!text().equals(whole); }catch(RuntimeException e){ seen=true; } in.add(s); n++; if(!seen) System.out.println(s.getSubject().visitWith(new Short())+" "+s.getPredicate().getLocalName()+" "+s.getObject().toString().replaceAll(".*[#/]","")); } System.out.println("statements "+n); }
      default->throw new Gap("rules, text or hidden"); } }catch(Gap g){ System.out.println("STOPPED: "+g.getMessage()); System.exit(2); } }
  static class Short implements RDFVisitor { public Object visitBlank(Resource r,AnonId x){ return "a value"; } public Object visitURI(Resource r,String u){ return r.getLocalName().isEmpty()?u:r.getLocalName(); } public Object visitLiteral(Literal l){ return l.getString(); } }
}
