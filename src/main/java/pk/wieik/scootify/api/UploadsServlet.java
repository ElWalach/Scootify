package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.ReportService;

import java.io.OutputStream;
import java.nio.file.Files;
import java.util.List;

/** {@code GET /api/uploads/{name}} – serves a report photo to its author or to staff. */
@WebServlet("/api/uploads/*")
public class UploadsServlet extends ApiServlet {
    private final ReportService reports = new ReportService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        List<String> segments = pathSegments(req);
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono pliku.");

        ReportService.Upload upload = reports.openUpload(user, segments.get(0));
        resp.setStatus(200);
        resp.setContentType(upload.contentType());
        resp.setContentLengthLong(Files.size(upload.file()));
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("Cache-Control", "private, max-age=3600"); // file names are immutable UUIDs
        if (!"HEAD".equals(req.getMethod())) {
            try (OutputStream out = resp.getOutputStream()) {
                Files.copy(upload.file(), out);
            }
        }
    }
}
