import java.nio.file.*; import java.util.*; import java.util.stream.*;
import org.apache.jena.query.*; import org.apache.jena.rdf.model.*; import org.apache.jena.riot.*; import org.apache.jena.vocabulary.*;

/** Domain model + application profile -> application model. It knows no domain: a missing rule stops it. */
public class Generate {
  static final String ACT="https://example.org/activity#", PRF="https://example.org/profile#", SH="http://www.w3.org/ns/shacl#";
  static Model in=ModelFactory.createDefaultModel(); static StringBuilder out=new StringBuilder(); static Set<String> uses=new TreeSet<>();
  static class Gap extends RuntimeException { Gap(String m){super(m);} }
  static Property act(String n){return in.createProperty(ACT,n);} static Property prf(String n){return in.createProperty(PRF,n);} static Property sh(String n){return in.createProperty(SH,n);}
  static String i(RDFNode r){return "<"+r.asResource().getURI()+">";}
  static Optional<Resource> one(Resource s,Property p){var v=s.listProperties(p).mapWith(Statement::getObject).toList(); if(v.size()>1) throw new Gap(name(s)+" has more than one "+p.getLocalName()); return v.stream().map(RDFNode::asResource).findFirst();}
  static String name(Resource r){return r.isAnon()?"a node without a name":r.getLocalName();}
  static String text(Resource s,Property p){var x=s.getProperty(p); if(x==null) throw new Gap(name(s)+" has no "+p.getLocalName()); return x.getString();}
  static String q(String s){return "\""+s.replace("\\","\\\\").replace("\"","\\\"")+"\"";}
  static String line(String s){return s.strip().replaceAll("\\s+"," ");}

  record Prop(Property path, Resource type, boolean required) {}
  static List<Prop> props(Resource cls){ var m=new LinkedHashMap<Property,Prop>();
    for(var shape:in.listSubjectsWithProperty(sh("targetClass"),cls).toList()) for(var s:shape.listProperties(sh("property")).toList()){ var r=s.getResource(); var p=r.getPropertyResourceValue(sh("path")); if(p==null||p.isAnon()) continue;
      var path=in.createProperty(p.getURI()); var old=m.get(path); var type=r.getPropertyResourceValue(sh("class")); boolean req=r.hasProperty(sh("minCount"))&&r.getProperty(sh("minCount")).getInt()>0;
      m.put(path,new Prop(path,type!=null?type:old==null?null:old.type,req||old!=null&&old.required)); }
    return m.values().stream().sorted(Comparator.comparing((Prop p)->p.path.getURI())).toList(); }
  static final String PROV="http://www.w3.org/ns/prov#";
  static boolean is(Property p,String kind){ return switch(kind){ case "BeginTime"->in.contains(p,RDFS.subPropertyOf,in.createResource(PROV+"generatedAtTime")); case "EndTime"->in.contains(p,RDFS.subPropertyOf,in.createResource(PROV+"invalidatedAtTime")); default->in.contains(p,RDF.type,in.createResource(ACT+kind)); }; }
  /** The sources of a part of the domain, for the part that comes from it. A part without a source is reported, not hidden. */
  static String sources(String part,List<Resource> from){ var l=from.stream().flatMap(r->r.listProperties(in.createProperty(PROV,"wasDerivedFrom")).toList().stream()).map(s->i(s.getObject())).distinct().sorted().toList();
    if(l.isEmpty()){ System.out.println("NO SOURCE: "+part); return ""; } use("G16 sources from the domain"); return " ;\n  <"+PROV+"wasDerivedFrom> "+String.join(" , ",l); }
  static List<Resource> nodes(Resource cls,Property path){ return in.listSubjectsWithProperty(sh("targetClass"),cls).toList().stream().flatMap(s->s.listProperties(sh("property")).toList().stream()).map(Statement::getResource).filter(r->r.hasProperty(sh("path"),path)).toList(); }

  public static void main(String[] a) throws Exception {
    for(int k=1;k<a.length;k++) RDFDataMgr.read(in,a[k]);
    try{ generate(); }catch(Gap g){ System.out.println("STOPPED: "+g.getMessage()); System.exit(2);}
    Files.writeString(Path.of(a[0]),out); System.out.println("written, rules used: "+uses); }

  static void generate(){
    var app=in.listSubjectsWithProperty(RDF.type,in.createResource(PRF+"Application")).next(); var account=one(app,prf("account"));
    var link=one(app,prf("accountLink")).orElse(null);
    out.append("# Generated. Do not edit.\n@prefix app: <https://example.org/app#> .\n@prefix sh: <"+SH+"> .\n@prefix rdfs: <http://www.w3.org/2000/01/rdf-schema#> .\n@prefix owl: <http://www.w3.org/2002/07/owl#> .\n\n");
    // G1 sign-in or not
    out.append(i(app)+" a owl:Ontology"); account.ifPresent(x->{use("G1 sign-in"); out.append(" ; app:accountClass "+i(x)+" ; app:roleProperty "+i(one(app,prf("roleProperty")).orElseThrow(()->new Gap("The account has no roleProperty"))));}); out.append(" .\n");
    account.ifPresent(x->out.append(i(x)+" a app:External .\n"));
    // G2 each kind of person with a role
    for(var p:sorted(in.listSubjectsWithProperty(prf("role")).toList())) out.append(i(one(p,prf("role")).get())+" a app:Role ; rdfs:label "+q(text(p,RDFS.label))+"@en .\n");
    // G3 kinds of thing: those with a shape
    var inputs=new TreeSet<Resource>(Comparator.comparing(Resource::getURI));
    for(var c:sorted(in.listObjectsOfProperty(sh("targetClass")).mapWith(RDFNode::asResource).toList())) if(account.filter(c::equals).isEmpty()) out.append(i(c)+" a app:Entity .\n");
    // G4 calculated values
    for(var r:in.listObjectsOfProperty(sh("construct")).toList()) for(var t:QueryFactory.create(prefixes()+r.asLiteral().getString()).getConstructTemplate().getTriples()) { use("G4 calculated value"); out.append("<"+t.getPredicate().getURI()+"> a app:Derived .\n"); }
    // G5 rules: the message of the profile, or else the words of the domain
    for(var r:sorted(in.listSubjectsWithProperty(RDF.type,in.createResource(SH+"SPARQLConstraint")).toList())){ if(r.isAnon()) throw new Gap("A rule has no name, so it cannot get a message"); 
      if(r.hasProperty(sh("message"))){use("G5a message of the profile"); out.append(i(r)+" sh:message "+q(text(r,sh("message")))+"@en .\n");} else {use("G5b message from the domain"); out.append(i(r)+" sh:message "+q(text(r,RDFS.comment))+"@en .\n");} }
    var access=new LinkedHashMap<String,String>(); var ended=new TreeSet<String>();
    for(var activity:sorted(in.listSubjectsWithProperty(RDFS.subClassOf,in.createResource(ACT+"Activity")).toList())) if(activity.hasProperty(prf("action"))) action(activity,account.orElse(null),link,access,ended,inputs);
    access.values().forEach(out::append); ended.forEach(out::append);
    // G12 a thing that a person chooses is shown by its only text
    for(var c:inputs){ var ts=in.listSubjectsWithProperty(sh("targetClass"),c).toList().stream().flatMap(s->s.listProperties(sh("property")).toList().stream().map(Statement::getResource)).filter(r->r.hasProperty(sh("datatype"),XSD.xstring)).map(r->r.getPropertyResourceValue(sh("path"))).distinct().toList();
      if(ts.size()!=1) throw new Gap("A person chooses a "+name(c)+", but it has "+ts.size()+" texts to show it by"); use("G12 choice shown by its text"); out.append(i(c)+" app:displayedBy "+i(ts.get(0))+" .\n"); }
  }
  static void use(String r){uses.add(r);}
  static List<Resource> sorted(List<Resource> l){return l.stream().distinct().sorted(Comparator.comparing(Resource::toString)).toList();}
  static String prefixes(){ var s=new StringBuilder(); for(var d:in.listSubjectsWithProperty(sh("prefix")).toList()) s.append("PREFIX "+text(d,sh("prefix"))+": <"+text(d,sh("namespace"))+">\n"); return s.toString(); }

  static void action(Resource activity,Resource account,Resource link,Map<String,String> access,Set<String> ended,Set<Resource> choices){
    for(var s:activity.listProperties().toList()) if(s.getPredicate().getNameSpace().equals(ACT)&&!Set.of("performer","object","performerIs","begins","ends","changes").contains(s.getPredicate().getLocalName())) throw new Gap(name(activity)+": no rule for act:"+s.getPredicate().getLocalName());
    var id=one(activity,prf("action")).get(); var performer=one(activity,act("performer")).orElseThrow(()->new Gap(name(activity)+" has no performer")); var role=one(performer,prf("role")).orElseThrow(()->new Gap(name(performer)+" has no role in the profile"));
    var object=one(activity,act("object")).orElse(null); var begins=one(activity,act("begins")).orElse(null); var ends=one(activity,act("ends")).orElse(null); var own=one(activity,act("performerIs")).orElse(null);
    var changes=sorted(activity.listProperties(act("changes")).mapWith(Statement::getResource).toList());
    if(begins==null&&ends==null&&changes.isEmpty()) throw new Gap(name(activity)+" begins nothing and ends nothing: there is no rule for another change");
    var b=new StringBuilder(i(id)+" a app:Action ; rdfs:label "+q(text(activity,RDFS.label))+"@en ; app:actor "+i(role)); use("G6 activity to action");
    if(object!=null) b.append(" ;\n  app:target "+i(object));
    var insert=new StringBuilder(); var where=new StringBuilder(); boolean who=account!=null&&!performer.equals(account)&&!in.listSubjectsWithProperty(sh("targetClass"),performer).toList().isEmpty();
    if(who){ use("G7 performer has a record"); if(link==null) throw new Gap("The profile has no accountLink"); b.append(" ;\n  app:precondition [ sh:ask "+q("ASK { ?performer "+i(link)+" $account }")+" ]"); }
    if(begins!=null){ use("G8 a thing begins"); insert.append("$new a "+i(begins)); var list=new ArrayList<String>(); boolean o=false;
      for(var p:props(begins)){ String v; if(is(p.path,"EndTime")||derived(p.path)) continue;
        if(is(p.path,"BeginTime")) v="$now"; 
        else if(object!=null&&object.equals(p.type)){ if(o) throw new Gap(name(begins)+" has two links to "+name(object)); o=true; v="$this"; }
        else if(performer.equals(p.type)){ if(!who) throw new Gap(name(begins)+" needs its "+name(performer)+", but nobody signs in"); where.append("?performer "+i(link)+" $account . "); v="?performer"; }
        else { use("G9 the person enters the other values"); v="$"+p.path.getLocalName(); list.add(i(p.path)); if(p.type!=null) choices.add(p.type); }
        insert.append(" ; "+i(p.path)+" "+v);
        if(is(p.path,"NotAfterBegin")){ notAfterToday(p,begins,access); } }
      if(!list.isEmpty()) b.append(" ;\n  app:input ( "+String.join(" ",list)+" )"); b.append(" ;\n  app:creates [ app:variable \"new\" ; app:class "+i(begins)+" ]"); }
    if(ends!=null){ use("G11 a thing ends"); if(!ends.equals(object)) throw new Gap(name(activity)+" ends a thing that is not its object"); var t=props(ends).stream().filter(p->is(p.path,"EndTime")).toList(); if(t.size()!=1) throw new Gap(name(ends)+" has "+t.size()+" end times");
      if(!insert.isEmpty()) insert.append(" . "); insert.append("$this "+i(t.get(0).path)+" $now"); var state="<"+ends.getURI()+".notEnded>"; b.append(" ;\n  app:inState "+state);
      var time=nodes(ends,t.get(0).path); var word=time.stream().filter(r->r.hasProperty(sh("name"))).findFirst().map(r->text(r,sh("name"))).orElseThrow(()->new Gap(name(t.get(0).path)+" has no name"));
      ended.add(state+" a app:State ; rdfs:label "+q("Not "+word.toLowerCase())+"@en ; app:stateOf "+i(ends)+sources(name(ends)+" not ended",time)+" ; app:condition [ sh:ask "+q("ASK { FILTER NOT EXISTS { $this "+i(t.get(0).path)+" ?time } }")+" ] .\n"); }
    var delete=new StringBuilder();
    if(!changes.isEmpty()){ use("G15 a thing changes"); if(object==null) throw new Gap(name(activity)+" changes values, but it has no object"); if(begins!=null) throw new Gap(name(activity)+" begins one thing and changes another: there is no rule for both");
      var list=new ArrayList<String>(); int n=0;
      for(var c:changes){ var p=props(object).stream().filter(x->x.path.equals(c)).findFirst().orElseThrow(()->new Gap(name(activity)+" changes "+name(c)+", which "+name(object)+" does not have"));
        if(derived(p.path)||is(p.path,"BeginTime")||is(p.path,"EndTime")) throw new Gap(name(activity)+" changes "+name(c)+", which nobody enters");
        var old="$this "+i(p.path)+" ?old"+n++; delete.append(old+" . "); where.append(p.required?old+" . ":"OPTIONAL { "+old+" } "); insert.append((insert.isEmpty()?"":" . ")+"$this "+i(p.path)+" $"+p.path.getLocalName()); list.add(i(p.path));
        if(p.type!=null) choices.add(p.type); if(is(p.path,"NotAfterBegin")) notAfterToday(p,object,access); }
      b.append(" ;\n  app:input ( "+String.join(" ",list)+" )"); }
    b.append(" ;\n  app:effect "+q((delete.isEmpty()?"":"DELETE { "+delete.toString().strip()+" } ")+"INSERT { "+insert+" } WHERE { "+where.toString().strip()+" }"));
    if(object!=null&&account!=null){ use("G13 the performer can read the object"); var when=own==null?"":" ; app:when [ sh:ask "+q("ASK { $this "+i(own)+"/"+i(link)+" $account }")+" ]";
      for(var s:in.listSubjectsWithProperty(sh("targetClass"),object).toList()) access.put(""+s+role+own,i(s)+" app:readableBy [ app:role "+i(role)+when+" ] .\n"); }
    if(own!=null&&account==null) throw new Gap(name(activity)+": only one person can do it, but nobody signs in");
    b.append(" ;\n  app:confirmation "+confirmation(text(activity,prf("confirmation")),object,begins)+sources(name(id),List.of(activity))+" .\n"); out.append(b);
  }
  static void notAfterToday(Prop p,Resource thing,Map<String,String> access){ use("G10 not after today"); for(var s:in.listSubjectsWithProperty(sh("targetClass"),thing).toList()) access.put("today"+p.path,i(s)+" sh:property [ sh:path "+i(p.path)+" ; app:notAfter app:today ; sh:message "+q(text(p.path,RDFS.comment))+"@en ] .\n"); }
  static boolean derived(Property p){ return in.listObjectsOfProperty(sh("construct")).toList().stream().anyMatch(r->QueryFactory.create(prefixes()+r.asLiteral().getString()).getConstructTemplate().getTriples().stream().anyMatch(t->t.getPredicate().hasURI(p.getURI()))); }
  static String confirmation(String text,Resource object,Resource begins){ use("G14 text of the confirmation"); var m=java.util.regex.Pattern.compile("\\{([\\w.]+)}").matcher(text); var where=new StringBuilder(); var vars=new StringBuilder(); var t=new StringBuilder(); int n=0;
    while(m.find()){ var path=new ArrayList<>(List.of(m.group(1).split("\\."))); Resource c=object; var from="$this"; if(path.get(0).equals("new")){path.remove(0); c=begins; from="$new";} var steps=new ArrayList<String>();
      for(var step:path){ var cc=c; if(c==null) throw new Gap("The text "+q(text)+" goes through a value that is not a thing"); var p=props(c).stream().filter(x->x.path.getLocalName().equals(step)).findFirst().orElseThrow(()->new Gap("The text uses "+step+", which "+name(cc)+" does not have")); steps.add(i(p.path)); c=p.type; }
      vars.append(" ?v"+n); where.append(from+" "+String.join("/",steps)+" ?v"+n+" . "); m.appendReplacement(t,java.util.regex.Matcher.quoteReplacement("{?v"+n+"}")); n++; }
    m.appendTail(t); return "[ rdfs:label "+q(t.toString())+"@en"+(n==0?"":" ; sh:select "+q("SELECT"+vars+" WHERE { "+where+"}"))+" ]"; }
}
