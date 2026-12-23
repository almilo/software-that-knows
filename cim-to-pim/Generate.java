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
  static boolean is(Property p,String kind){ return switch(kind){ case "BeginTime"->in.contains(p,RDFS.subPropertyOf,in.createResource(PROV+"generatedAtTime")); case "EndTime"->in.contains(p,RDFS.subPropertyOf,in.createResource(PROV+"invalidatedAtTime")); case "PlannedTime"->in.contains(p,RDFS.subPropertyOf,act("takesPlaceAt")); default->in.contains(p,RDF.type,in.createResource(ACT+kind)); }; }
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
    for(var view:sorted(in.listSubjectsWithProperty(prf("viewOf")).toList())) view(view,one(view,prf("viewOf")).get(),account.orElse(null),link,access,ended);
    keys();
    for(var a:sorted(in.listSubjectsWithProperty(prf("action")).toList())) one(a,act("object")).ifPresent(k->{ var name=i(one(a,prf("action")).get()); if(!out.toString().contains("app:rowAction "+name)) System.out.println("NO VIEW: nobody can choose the "+name(k)+" for "+name(a)); });
    access.values().forEach(out::append); ended.forEach(out::append);
    // G12 a thing that a person chooses is shown by its only text
    for(var c:inputs){ var ts=in.listSubjectsWithProperty(sh("targetClass"),c).toList().stream().flatMap(s->s.listProperties(sh("property")).toList().stream().map(Statement::getResource)).filter(r->r.hasProperty(sh("datatype"),XSD.xstring)).map(r->r.getPropertyResourceValue(sh("path"))).distinct().toList();
      if(ts.size()!=1) throw new Gap("A person chooses a "+name(c)+", but it has "+ts.size()+" texts to show it by"); use("G12 choice shown by its text"); out.append(i(c)+" app:displayedBy "+i(ts.get(0))+" .\n"); }
  }
  static void use(String r){uses.add(r);}
  static List<Resource> sorted(List<Resource> l){return l.stream().distinct().sorted(Comparator.comparing(Resource::toString)).toList();}
  static String prefixes(){ var s=new StringBuilder(); for(var d:in.listSubjectsWithProperty(sh("prefix")).toList()) s.append("PREFIX "+text(d,sh("prefix"))+": <"+text(d,sh("namespace"))+">\n"); return s.toString(); }

  static void action(Resource activity,Resource account,Resource link,Map<String,String> access,Set<String> ended,Set<Resource> choices){
    for(var s:activity.listProperties().toList()) if(s.getPredicate().getNameSpace().equals(ACT)&&!Set.of("performer","object","performerIs","begins","ends","changes","objectIs").contains(s.getPredicate().getLocalName())) throw new Gap(name(activity)+": no rule for act:"+s.getPredicate().getLocalName());
    var id=one(activity,prf("action")).get(); var performer=one(activity,act("performer")).orElseThrow(()->new Gap(name(activity)+" has no performer")); var role=one(performer,prf("role")).orElseThrow(()->new Gap(name(performer)+" has no role in the profile"));
    var object=one(activity,act("object")).orElse(null); var begins=one(activity,act("begins")).orElse(null); var ends=one(activity,act("ends")).orElse(null); var own=one(activity,act("performerIs")).orElse(null);
    var changes=sorted(activity.listProperties(act("changes")).mapWith(Statement::getResource).toList());
    if(begins==null&&ends==null&&changes.isEmpty()) throw new Gap(name(activity)+" begins nothing and ends nothing: there is no rule for another change");
    var b=new StringBuilder(i(id)+" a app:Action ; rdfs:label "+q(text(activity,RDFS.label))+"@en ; app:actor "+i(role)); use("G6 activity to action");
    if(object!=null) b.append(" ;\n  app:target "+i(object));
    var insert=new StringBuilder(); var where=new StringBuilder(); boolean who=account!=null&&!performer.equals(account)&&!in.listSubjectsWithProperty(sh("targetClass"),performer).toList().isEmpty();
    if(who){ use("G7 performer has a record"); if(link==null) throw new Gap("The profile has no accountLink"); b.append(" ;\n  app:precondition [ sh:ask "+q("ASK { ?performer "+i(link)+" $account }")+" ]"); }
    if(begins!=null){ use("G8 a thing begins"); insert.append("$new a "+i(begins)); var list=new ArrayList<String>(); boolean o=false, mine=false;
      for(var p:props(begins)){ String v; if(is(p.path,"EndTime")||derived(p.path)) continue;
        if(is(p.path,"BeginTime")) v="$now"; 
        else if(object!=null&&object.equals(p.type)){ if(o) throw new Gap(name(begins)+" has two links to "+name(object)); o=true; v="$this"; }
        else if(performer.equals(p.type)){ if(mine) throw new Gap(name(begins)+" has two links to "+name(performer)+": nothing says which one is the person who does it"); mine=true; if(!who) throw new Gap(name(begins)+" needs its "+name(performer)+", but nobody signs in"); where.append("?performer "+i(link)+" $account . "); v="?performer"; }
        else { use("G9 the person enters the other values"); v="$"+p.path.getLocalName(); list.add(i(p.path)); if(p.type!=null) choices.add(p.type); }
        insert.append(" ; "+i(p.path)+" "+v);
        if(is(p.path,"NotAfterBegin")){ notAfterToday(p,begins,access); } }
      if(!list.isEmpty()) b.append(" ;\n  app:input ( "+String.join(" ",list)+" )"); b.append(" ;\n  app:creates [ app:variable \"new\" ; app:class "+i(begins)+" ]"); }
    if(ends!=null){ use("G11 a thing ends"); if(!ends.equals(object)) throw new Gap(name(activity)+" ends a thing that is not its object"); var t=props(ends).stream().filter(p->is(p.path,"EndTime")).toList(); if(t.size()!=1) throw new Gap(name(ends)+" has "+t.size()+" end times");
      if(!insert.isEmpty()) insert.append(" . "); insert.append("$this "+i(t.get(0).path)+" $now"); b.append(" ;\n  app:inState "+state(ends,false,ended)); }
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
  // --- Views ---
  static boolean yes(Resource view,String term){ return view.hasProperty(prf(term))&&view.getProperty(prf(term)).getBoolean(); }
  static boolean lookup(Resource a){ return !a.hasProperty(act("begins"))&&!a.hasProperty(act("ends"))&&!a.hasProperty(act("changes")); }
  static List<Resource> list(Resource s,Property p){ var l=one(s,p); return l.isEmpty()?List.of():l.get().as(RDFList.class).asJavaList().stream().map(RDFNode::asResource).toList(); }
  static List<Resource> all(Resource s,Property p){ return sorted(s.listProperties(p).mapWith(Statement::getResource).toList()); }
  static String known(Prop p,Resource kind,Property what){ return nodes(kind,p.path).stream().filter(n->n.hasProperty(what)).map(n->n.getProperty(what).getObject().asLiteral().getLexicalForm()).findFirst().orElseThrow(()->new Gap(name(p.path)+" has no "+what.getLocalName())); }
  static List<Prop> ordered(Resource kind){ return props(kind).stream().sorted(Comparator.comparingInt((Prop p)->Integer.parseInt(known(p,kind,sh("order"))))).toList(); }
  static boolean text(Prop p,Resource kind){ return nodes(kind,p.path).stream().anyMatch(n->n.hasProperty(sh("datatype"),XSD.xstring)); }
  static Optional<Resource> key(Resource kind){ var k=list(kind,in.createProperty(OWL.NS+"hasKey")); if(k.size()>1) throw new Gap(name(kind)+" has a key of more than one value"); return k.stream().findFirst(); }

  /** For each calculated value of a kind of thing, the values of the same thing that it is calculated from. */
  static Map<Property,Set<Property>> calculated(Resource kind){ var m=new HashMap<Property,Set<Property>>(); var own=props(kind).stream().map(Prop::path).collect(Collectors.toSet());
    for(var r:in.listObjectsOfProperty(sh("construct")).toList()){ var query=QueryFactory.create(prefixes()+r.asLiteral().getString()); var from=new HashSet<Property>();
      org.apache.jena.sparql.syntax.ElementWalker.walk(query.getQueryPattern(),new org.apache.jena.sparql.syntax.ElementVisitorBase(){ @Override public void visit(org.apache.jena.sparql.syntax.ElementPathBlock b){ b.patternElts().forEachRemaining(t->{ if(t.getSubject().isVariable()&&t.getSubject().getName().equals("this")&&t.isTriple()&&t.getPredicate().isURI()){ var p=in.createProperty(t.getPredicate().getURI()); if(own.contains(p)) from.add(p); } }); } });
      for(var t:query.getConstructTemplate().getTriples()){ var p=in.createProperty(t.getPredicate().getURI()); if(own.contains(p)) m.put(p,from); } }
    return m; }
  /** A person looks things up, or chooses the one that an activity is done to. */
  static void view(Resource view,Resource activity,Resource account,Resource link,Map<String,String> access,Set<String> ended){
    var kind=one(activity,act("object")).orElseThrow(()->new Gap(name(activity)+" has no object to show")); var performers=all(activity,act("performer")); if(performers.isEmpty()) throw new Gap(name(activity)+" has no performer");
    var own=one(activity,act("performerIs")).orElse(null); var which=one(activity,act("objectIs")).map(Resource::getLocalName).orElse(null); if(which!=null&&!Set.of("Ongoing","Ended","StillAhead").contains(which)) throw new Gap(name(activity)+": no rule for act:"+which);
    boolean open=activity.hasProperty(act("ends"))||"Ongoing".equals(which), over="Ended".equals(which), ahead="StillAhead".equals(which); if(open&&over) throw new Gap(name(activity)+" ends a thing that has ended"); if(ahead) use("V11 only what takes place later"); else if(which!=null) use("V10 only the ongoing or the ended ones"); use(lookup(activity)?"V1 a look-up is a view":"V2 a view to choose the object");
    var b=new StringBuilder(i(view)+" a app:View ; rdfs:label "+q(text(view,RDFS.label))+"@en ; app:shows "+i(kind)); var ps=ordered(kind); var hidden=all(view,prf("leavesOut"));
    for(var p:performers) b.append(" ; app:actor "+i(one(p,prf("role")).orElseThrow(()->new Gap(name(p)+" has no role in the profile"))));
    if(open||over) b.append(" ;\n  app:inState "+state(kind,over,ended)); if(ahead) b.append(" ;\n  app:inState "+ahead(kind,ended));
    // V9 a calculated value takes the place of the values that it comes from
    var shown=new ArrayList<>(ps); calculated(kind).forEach((value,from)->{ var v=ps.stream().filter(p->p.path.equals(value)).findFirst().get(); shown.remove(v); int at=0; while(at<shown.size()&&!from.contains(shown.get(at).path)) at++;
      if(at<shown.size()) use("V9 a calculated value replaces its parts"); shown.add(at,v); shown.removeIf(p->from.contains(p.path)); });
    // V3 the columns: what is known of the thing, without what is the same in each row
    var columns=new ArrayList<String>(); for(var p:shown){ if(p.path.equals(own)||open&&is(p.path,"EndTime")||hidden.contains(p.path)) continue;
      if(p.type==null){ columns.add("[ sh:path "+i(p.path)+" ]"); continue; }
      var by=list(p.type,act("knownBy")); if(by.isEmpty()) throw new Gap("A view shows a "+name(p.type)+", but nothing says by what a person knows it"); use("V4 a link is shown by what a person knows it by");
      for(var x:by){ var y=props(p.type).stream().filter(z->z.path.equals(x)).findFirst().orElseThrow(()->new Gap(name(p.type)+" has no "+name(x))); columns.add("[ sh:path ( "+i(p.path)+" "+i(x)+" ) ; sh:name "+q(by.size()==1?known(p,kind,sh("name")):known(y,p.type,sh("name")))+"@en ]"); } }
    b.append(" ;\n  app:column ( "+String.join(" ",columns)+" )");
    // V5 the order: by the begin, or else by what a person knows it by, and then by the key
    var order=new ArrayList<String>(); var key=key(kind); ps.stream().filter(p->is(p.path,"BeginTime")).forEach(p->order.add("[ sh:path "+i(p.path)+(yes(view,"newestFirst")?" ; app:descending true":"")+" ]"));
    if(order.isEmpty()) ps.stream().filter(p->is(p.path,"PlannedTime")).forEach(p->{ use("V12 what takes place is in the order of its time"); order.add("[ sh:path "+i(p.path)+(yes(view,"newestFirst")?" ; app:descending true":"")+" ]"); for(var x:list(kind,act("knownBy"))) if(!x.equals(p.path)) order.add("[ sh:path "+i(x)+" ; app:ignoreCase true ]"); });
    if(order.isEmpty()){ for(var x:list(kind,act("knownBy"))){ var y=ps.stream().filter(z->z.path.equals(x)).findFirst().orElseThrow(()->new Gap(name(kind)+" has no "+name(x))); order.add("[ sh:path "+i(x)+(text(y,kind)&&!yes(view,"caseCounts")?" ; app:ignoreCase true":"")+" ]"); } key.filter(k->!list(kind,act("knownBy")).contains(k)).ifPresent(k->order.add("[ sh:path "+i(k)+" ]")); }
    if(order.isEmpty()) throw new Gap("Nothing says how to sort the "+name(kind)+" rows"); b.append(" ;\n  app:orderBy ( "+String.join(" ",order)+" )");
    // V6 a search looks in every text of the thing
    var search=view.hasProperty(prf("searchOn"))?list(view,prf("searchOn")).stream().map(x->{ if(ps.stream().noneMatch(p->p.path.equals(x))) throw new Gap(name(kind)+" has no "+name(x)); return i(x); }).toList():ps.stream().filter(p->text(p,kind)&&!hidden.contains(p.path)).map(p->i(p.path)).toList();
    if(!search.isEmpty()){ use("V6 search in the texts"); b.append(" ;\n  app:searchOn ( "+String.join(" ",search)+" ) ; app:noMatchText "+q(text(view,prf("noMatchText")))+"@en"); if(yes(view,"searchFromStart")) b.append(" ; app:searchMatch app:startsWith"); }
    b.append(" ;\n  app:emptyText "+q(text(view,prf("emptyText")))+"@en");
    // V7 the actions on a row: its own, and in a look-up those of its performers on this kind of thing
    for(var a:sorted(in.listSubjectsWithProperty(prf("action")).toList())) if(a.equals(activity)||lookup(activity)&&a.hasProperty(act("object"),kind)&&all(a,act("performer")).stream().allMatch(performers::contains)&&in.listSubjectsWithProperty(prf("viewOf"),a).toList().isEmpty()) b.append(" ;\n  app:rowAction "+i(one(a,prf("action")).get()));
    b.append(sources(name(view),List.of(activity,view))+" .\n"); out.append(b);
    if(account!=null) for(var p:performers){ var role=one(p,prf("role")).get(); for(var s:in.listSubjectsWithProperty(sh("targetClass"),kind).toList()) access.put(""+s+role+own,i(s)+" app:readableBy [ app:role "+i(role)+(own==null?"":" ; app:when [ sh:ask "+q("ASK { $this "+i(own)+"/"+i(link)+" $account }")+" ]")+" ] .\n"); }
  }
  /** A key is a value that no other thing of the kind has. */
  static void keys(){ for(var kind:sorted(in.listSubjectsWithProperty(in.createProperty(OWL.NS+"hasKey")).toList())) for(var k:key(kind).stream().toList()){ use("V8 a key is unique"); var p=props(kind).stream().filter(x->x.path.equals(k)).findFirst().orElseThrow(()->new Gap(name(kind)+" has no "+name(k)));
    var message=k.hasProperty(prf("takenMessage"))?text(k,prf("takenMessage")):"Another "+text(kind,RDFS.label).toLowerCase()+" has this "+known(p,kind,sh("name"))+"."; var shape=in.listSubjectsWithProperty(sh("targetClass"),kind).next(); out.append(i(shape)+" sh:property [ sh:path "+i(k)+" ; app:unique true ; sh:message "+q(message)+"@en ] .\n"); } }

  /** The state of a thing that has not ended, or that has. */
  static String state(Resource kind,boolean over,Set<String> states){ var t=props(kind).stream().filter(p->is(p.path,"EndTime")).toList(); if(t.size()!=1) throw new Gap(name(kind)+" has "+t.size()+" end times");
    var end=t.get(0); var word=known(end,kind,sh("name")); var own=in.listSubjectsWithProperty(act("stateOf"),kind).toList().stream().filter(x->x.hasProperty(act("means"),act(over?"Ended":"Ongoing"))).toList(); if(own.size()>1) throw new Gap(name(kind)+" has "+own.size()+" names for one state"); if(!own.isEmpty()) use("G17 the domain names a state");
    var iri=own.isEmpty()?"<"+kind.getURI()+(over?".ended>":".notEnded>"):i(own.get(0)); var has="$this "+i(end.path)+" ?time";
    states.add(iri+" a app:State ; rdfs:label "+q(!own.isEmpty()?text(own.get(0),RDFS.label):over?word:"Not "+word.toLowerCase())+"@en ; app:stateOf "+i(kind)+sources(name(kind)+(over?" ended":" not ended"),Stream.concat(own.stream(),nodes(kind,end.path).stream()).toList())+" ; app:condition [ sh:ask "+q(over?"ASK { "+has+" }":"ASK { FILTER NOT EXISTS { "+has+" } }")+" ] .\n"); return iri; }
  /** The state of a thing that takes place later than now. */
  static String ahead(Resource kind,Set<String> states){ var t=props(kind).stream().filter(p->is(p.path,"PlannedTime")).toList(); if(t.size()!=1) throw new Gap(name(kind)+" has "+t.size()+" planned times"); var iri="<"+kind.getURI()+".ahead>";
    states.add(iri+" a app:State ; rdfs:label \"Still ahead\"@en ; app:stateOf "+i(kind)+sources(name(kind)+" still ahead",nodes(kind,t.get(0).path))+" ; app:condition [ sh:ask "+q("ASK { $this "+i(t.get(0).path)+" ?time FILTER (?time > $now) }")+" ] .\n"); return iri; }
  static void notAfterToday(Prop p,Resource thing,Map<String,String> access){ use("G10 not after today"); for(var s:in.listSubjectsWithProperty(sh("targetClass"),thing).toList()) access.put("today"+p.path,i(s)+" sh:property [ sh:path "+i(p.path)+" ; app:notAfter app:today ; sh:message "+q(text(p.path,RDFS.comment))+"@en ] .\n"); }
  static boolean derived(Property p){ return in.listObjectsOfProperty(sh("construct")).toList().stream().anyMatch(r->QueryFactory.create(prefixes()+r.asLiteral().getString()).getConstructTemplate().getTriples().stream().anyMatch(t->t.getPredicate().hasURI(p.getURI()))); }
  static String confirmation(String text,Resource object,Resource begins){ use("G14 text of the confirmation"); var m=java.util.regex.Pattern.compile("\\{([\\w.]+)}").matcher(text); var where=new StringBuilder(); var vars=new StringBuilder(); var t=new StringBuilder(); int n=0;
    while(m.find()){ var path=new ArrayList<>(List.of(m.group(1).split("\\."))); Resource c=object; var from="$this"; if(path.get(0).equals("new")){path.remove(0); c=begins; from="$new";} var steps=new ArrayList<String>();
      for(var step:path){ var cc=c; if(c==null) throw new Gap("The text "+q(text)+" goes through a value that is not a thing"); var p=props(c).stream().filter(x->x.path.getLocalName().equals(step)).findFirst().orElseThrow(()->new Gap("The text uses "+step+", which "+name(cc)+" does not have")); steps.add(i(p.path)); c=p.type; }
      vars.append(" ?v"+n); where.append(from+" "+String.join("/",steps)+" ?v"+n+" . "); m.appendReplacement(t,java.util.regex.Matcher.quoteReplacement("{?v"+n+"}")); n++; }
    m.appendTail(t); return "[ rdfs:label "+q(t.toString())+"@en"+(n==0?"":" ; sh:select "+q("SELECT"+vars+" WHERE { "+where+"}"))+" ]"; }
}
