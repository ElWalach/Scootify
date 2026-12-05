package pk.wieik.scootify.api;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import pk.wieik.scootify.service.RelocationService;
import pk.wieik.scootify.service.RelocationService.Delivery;
import pk.wieik.scootify.service.UploadStore;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code GET /api/service/relocations/{taskId}} and, per vehicle, {@code POST …/vehicles/{scooterId}/pickup} and
 * {@code POST …/vehicles/{scooterId}/deliver} (multipart: {@code zdjecie}, {@code szerokosc}, {@code dlugosc},
 * {@code checklista}). Serwisant or administrator; {@link ApiSecurityFilter} guards the path.
 */
@WebServlet({"/api/service/relocations/*"})
@MultipartConfig(maxFileSize = UploadStore.MAX_BYTES, maxRequestSize = UploadStore.MAX_BYTES + 512 * 1024)
public class ServiceRelocationsServlet extends ApiServlet {
    private final RelocationService service = new RelocationService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        List<String> segments = pathSegments(req);
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        Json.write(resp, 200, service.get(user, pathInt(segments, 0)));
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        List<String> segments = pathSegments(req);
        if (segments.size() != 4 || !"vehicles".equals(segments.get(1))) {
            throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
        int taskId = pathInt(segments, 0);
        int scooterId = pathInt(segments, 2);
        switch (segments.get(3)) {
            case "pickup" -> Json.write(resp, 200, service.pickUp(user, taskId, scooterId));
            case "deliver" -> Json.write(resp, 200, service.deliver(user, taskId, scooterId, readDelivery(req)));
            default -> throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
    }

    /** Reads the multipart form; the photo is limited by the container, the text fields by the request size. */
    private static Delivery readDelivery(HttpServletRequest req) throws IOException {
        String contentType = req.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("multipart/form-data")) {
            throw ApiException.walidacja("Oczekiwano nagłówka Content-Type: multipart/form-data.");
        }
        try {
            byte[] photo = null;
            String photoType = null;
            Part part = req.getPart("zdjecie");
            if (part != null) {
                try (InputStream in = part.getInputStream()) {
                    photo = in.readNBytes(UploadStore.MAX_BYTES + 1);
                }
                photoType = part.getContentType();
            }
            return new Delivery(photo, photoType, text(req, "szerokosc"), text(req, "dlugosc"),
                    text(req, "checklista"));
        } catch (IllegalStateException tooLarge) { // container limit (maxFileSize / maxRequestSize) exceeded
            throw ApiException.walidacja("Zdjęcie może mieć najwyżej 5 MB.",
                    Map.of("zdjecie", "Zdjęcie może mieć najwyżej 5 MB."));
        } catch (ServletException e) {
            throw ApiException.walidacja("Nieprawidłowe żądanie multipart.");
        }
    }

    private static String text(HttpServletRequest req, String name) throws IOException, ServletException {
        Part part = req.getPart(name);
        if (part == null) return null;
        try (InputStream in = part.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
