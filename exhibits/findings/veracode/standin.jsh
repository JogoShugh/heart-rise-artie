import com.artie.heart.gateway.fixtures.*;
import org.http4k.core.*;
import org.http4k.server.*;

var v = new VeracodeUpstream();
v.getFindings().add(new VeracodeFinding(1048601L, "OPEN", "NONE", 4, "UNRESOLVED", new java.util.ArrayList<>()));
v.getFindings().add(new VeracodeFinding(1048602L, "OPEN", "NONE", 5, "UNRESOLVED", new java.util.ArrayList<>()));
v.getFindings().add(new VeracodeFinding(1048603L, "OPEN", "NONE", 3, "UNRESOLVED", new java.util.ArrayList<>()));
var prefix = "/appsec/v2/applications/" + VeracodeUpstream.APPLICATION;
kotlin.jvm.functions.Function1<Request, Response> h = r -> {
    var path = r.getUri().getPath();
    var stripped = path.startsWith(prefix) ? path.substring(prefix.length()) : path;
    return v.getHandler().invoke(r.uri(r.getUri().path(stripped)));
};
var server = Http4kServerKt.asServer(h, new Jetty(9100)).start();
System.out.println("veracode stand-in on 9100");
Thread.currentThread().join();
