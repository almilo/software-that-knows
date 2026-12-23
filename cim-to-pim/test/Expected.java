import java.nio.file.*; import java.time.*; import java.util.*; import org.softwarethatknows.app.core.*;
/** Runs scenarios on the reference engine and prints their results. args: vocabulary model data scenarios */
public class Expected { public static void main(String[] a){ var k=Knowledge.load(Path.of(a[0]),Path.of(a[1])); var data=Rdf.read(List.of(a[2])); for(var s:Scenarios.load(k,Rdf.read(List.of(a[3])))) System.out.println(Scenarios.text(s,Scenarios.run(k,data,s,LocalDateTime.of(2026,12,20,9,0))).strip()+"\n"); } }
