package pk.wieik.scootify.api;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import pk.wieik.scootify.service.ReportService;
import pk.wieik.scootify.service.ReportService.Report;
import pk.wieik.scootify.service.UploadStore;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code POST /api/reports} (JSON), {@code POST /api/reports/{id}/photo} (multipart {@code zdjecie}), and for
 * administrators and serwisants the staff listing {@code GET /api/reports} and {@code GET /api/reports/{id}}.
 * {@link ApiSecurityFilter} does not guard {@code /api/reports}, so the GET role checks are made here.
 */
@WebServlet({"/api/reports", "/api/reports/*"})
@MultipartConfig(maxFileSize = UploadStore.MAX_BYTES, maxRequestSize = UploadStore.MAX_BYTES + 512 * 1024)
public class ReportsServlet extends ApiServlet {
    private final ReportService reports = new ReportService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        if (!user.isService()) throw ApiException.brakUprawnien();
        List<String> segments = pathSegments(req);
        if (segments.isEmpty()) {
            Json.write(resp, 200, reports.list(user, req.getParameter("status"), req.getParameter("priorytet"),
                    req.getParameter("hulajnoga"), req.getParameter("przypisany"), PageRequest.from(req)));
        } else if (segments.size() == 1) {
            Json.write(resp, 200, reports.detail(user, pathInt(segments, 0)));
        } else {
            throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        List<String> segments = pathSegments(req);
        if (segments.isEmpty()) {
            Report created = reports.create(user, Json.read(req, ReportService.CreateRequest.class));
            Json.created(req, resp, created.id(), created);
        } else if (segments.size() == 2 && segments.get(1).equals("photo")) {
            int id = pathInt(segments, 0);
            Part part = photoPart(req);
            byte[] data;
            try (InputStream in = part.getInputStream()) {
                data = in.readNBytes(UploadStore.MAX_BYTES + 1);
            }
            Json.write(resp, 200, reports.attachPhoto(user, id, data, part.getContentType()));
        } else {
            throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
    }

    private static Part photoPart(HttpServletRequest req) throws IOException {
        String contentType = req.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("multipart/form-data")) {
            throw ApiException.walidacja("Oczekiwano nagłówka Content-Type: multipart/form-data.");
        }
        try {
            Part part = req.getPart("zdjecie");
            if (part == null) {
                throw ApiException.walidacja("Brak pliku „zdjecie”.", Map.of("zdjecie", "Plik jest wymagany."));
            }
            return part;
        } catch (IllegalStateException tooLarge) { // container limit (maxFileSize / maxRequestSize) exceeded
            throw ApiException.walidacja("Zdjęcie może mieć najwyżej 5 MB.",
                    Map.of("zdjecie", "Zdjęcie może mieć najwyżej 5 MB."));
        } catch (ServletException e) {
            throw ApiException.walidacja("Nieprawidłowe żądanie multipart.");
        }
    }
}
