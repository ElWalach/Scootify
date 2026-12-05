package pk.wieik.scootify.testing;

import org.apache.catalina.LifecycleException;
import org.apache.catalina.WebResourceRoot;
import org.apache.catalina.core.StandardContext;
import org.apache.catalina.servlets.DefaultServlet;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.webresources.DirResourceSet;
import org.apache.catalina.webresources.StandardRoot;
import org.apache.tomcat.util.scan.StandardJarScanner;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Embedded Tomcat 11 serving the app from target/classes under context path /scootify.
 * The DB file must be configured (scootify.db.path / SCOOTIFY_DB_PATH / Database.useFile) before start.
 */
public final class TestServer implements AutoCloseable {
    public static final String CONTEXT_PATH = "/scootify";

    private final Tomcat tomcat;
    private final HttpClient client;

    private TestServer(Tomcat tomcat) {
        this.tomcat = tomcat;
        this.client = HttpClient.newBuilder()
                .cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** Starts on a random free port. */
    public static TestServer start() throws Exception {
        return new TestServer(startTomcat(0, null));
    }

    /**
     * Starts on a random free port with {@code webapp} as the document root (static files such as a fake
     * {@code index.html}). Unlike {@link #start()} it registers Tomcat's default servlet, as the real container does.
     */
    public static TestServer start(Path webapp) throws Exception {
        return new TestServer(startTomcat(0, webapp));
    }

    /** Starts Tomcat on the given port (0 = random) and returns it; also used by DevServer. */
    public static Tomcat startTomcat(int port) throws Exception {
        return startTomcat(port, null);
    }

    static Tomcat startTomcat(int port, Path webapp) throws Exception {
        Path classes = Path.of("target", "classes").toAbsolutePath();
        if (!Files.isDirectory(classes)) {
            throw new IllegalStateException("target/classes not found; compile first: " + classes);
        }
        Path base = Files.createTempDirectory("scootify-tomcat-");
        Tomcat tomcat = new Tomcat();
        tomcat.setBaseDir(base.toString());
        tomcat.setPort(port);
        tomcat.getConnector().setProperty("address", "127.0.0.1");

        String docBase = webapp == null ? base.toString() : webapp.toAbsolutePath().toString();
        StandardContext ctx = (StandardContext) tomcat.addContext(CONTEXT_PATH, docBase);
        ctx.setParentClassLoader(TestServer.class.getClassLoader()); // needed under exec:java
        ctx.setAddWebinfClassesResources(true);
        ctx.addLifecycleListener(new org.apache.catalina.startup.ContextConfig());
        StandardJarScanner scanner = (StandardJarScanner) ctx.getJarScanner();
        scanner.setScanClassPath(false);
        scanner.setScanManifest(false);
        WebResourceRoot resources = new StandardRoot(ctx);
        resources.addPreResources(new DirResourceSet(resources, "/WEB-INF/classes", classes.toString(), "/"));
        ctx.setResources(resources);
        if (webapp != null) {
            Tomcat.addServlet(ctx, "default", new DefaultServlet());
            ctx.addServletMappingDecoded("/", "default");
        }

        tomcat.start();
        return tomcat;
    }

    public int port() {
        return tomcat.getConnector().getLocalPort();
    }

    public URI baseUri() {
        return URI.create("http://127.0.0.1:" + port() + CONTEXT_PATH);
    }

    public URI uri(String path) {
        return URI.create(baseUri() + path);
    }

    /** Client with a cookie manager (sessions work) that does not follow redirects. */
    public HttpClient client() {
        return client;
    }

    @Override
    public void close() throws LifecycleException {
        tomcat.stop();
        tomcat.destroy();
    }
}
