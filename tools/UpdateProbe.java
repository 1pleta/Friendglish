import java.nio.file.*;
import java.io.*;
import java.util.*;
import kotlin.Unit;

// Run against a disposable installation and a signed build-release.ps1 feed.
class UpdateProbe {
    static void reject(Runnable operation) {
        try { operation.run(); } catch (Exception expected) { return; }
        throw new AssertionError("Unexpected acceptance");
    }
    public static void main(String[] args) throws Exception {
        Path root=Path.of(args[0]), feed=Path.of(args[1]);
        LocalRelease local=new LocalRelease(feed);
        List<String> requests=new ArrayList<>();
        ReleaseSource observed=url->{requests.add(url);return local.open(url);};
        UpdateEngine engine=new UpdateEngine(root,observed);
        UpdatePlan plan=Objects.requireNonNull(engine.check());
        Path stage=engine.stage(plan,false,n->Unit.INSTANCE);
        if(requests.stream().filter(u->u.endsWith(".bin")).count()!=2 || plan.getChanged().size()!=2)
            throw new AssertionError("Expected two changed files");
        long actual=0;
        for(String url:requests) if(url.endsWith(".bin")) actual+=Files.size(feed.resolve(url.substring(url.lastIndexOf('/')+1)));
        if(actual!=plan.getBytes()) throw new AssertionError("Transfer count mismatch");
        UpdateEngine offline=new UpdateEngine(root,url->{throw new IllegalStateException("offline");});
        reject(offline::check);
        UpdateEngine invalid=new UpdateEngine(root,url->url.endsWith(".sig")?new ByteArrayInputStream(new byte[64]):local.open(url));
        reject(invalid::check);
        UpdateEngine corrupt=new UpdateEngine(root,url->url.endsWith(".bin")?new ByteArrayInputStream(new byte[0]):local.open(url));
        reject(()->corrupt.stage(plan,false,n->Unit.INSTANCE));
        for(String path:List.of("../x","app/../../x","runtime/a:b","app/CON.txt","app/a\\b","app/test."))
            reject(()->UpdateEngineKt.safeRelative(path));
        if(UpdateEngineKt.compareVersions("0.3.0.6","0.3.0.7")>=0)throw new AssertionError();
        Path full=engine.stage(plan,true,n->Unit.INSTANCE);
        if(new UpdateEngine(full.resolve("next"),local).check()!=null) throw new AssertionError("Reinstallation allowed");
        System.out.println("verified bytes="+actual+" files="+plan.getChanged().size());
        Files.writeString(Path.of(args[2]),stage.toString());
    }
}
