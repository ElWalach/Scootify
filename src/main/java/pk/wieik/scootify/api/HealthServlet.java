package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.repository.SchemaVersionRepository;

import java.io.IOException;

/** {@code GET /api/health} – public liveness probe. */
@WebServlet("/api/health")
public class HealthServlet extends ApiServlet {
    public static final String VERSION = "1.0.0";

    public record Health(String status, String wersja, int schemat) {}

    private final SchemaVersionRepository schema = new SchemaVersionRepository();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Json.write(resp, 200, new Health("ok", VERSION, schema.currentVersion()));
    }
}
