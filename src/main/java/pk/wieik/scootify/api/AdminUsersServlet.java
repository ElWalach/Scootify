package pk.wieik.scootify.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.AdminUserService;
import pk.wieik.scootify.service.AdminUserService.AdminUser;
import pk.wieik.scootify.service.AdminUserService.CreateRequest;
import pk.wieik.scootify.service.AdminUserService.Params;
import pk.wieik.scootify.service.AdminUserService.UpdateRequest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code /api/admin/users} (list, create) and {@code /api/admin/users/{id}} (detail, PATCH, DELETE). The JSON body
 * is checked for types here; the rules are in {@link AdminUserService}.
 */
@WebServlet({"/api/admin/users", "/api/admin/users/*"})
public class AdminUsersServlet extends ApiServlet {
    private final AdminUserService users = new AdminUserService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser admin = requireAdmin(req);
        List<String> segments = pathSegments(req);
        if (segments.isEmpty()) {
            Params params = new Params(req.getParameter("q"), req.getParameter("rola"),
                    req.getParameter("zablokowany"));
            Json.write(resp, 200, users.list(admin, params, PageRequest.from(req)));
        } else {
            Json.write(resp, 200, users.detail(admin, memberId(segments)));
        }
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser admin = requireAdmin(req);
        if (!pathSegments(req).isEmpty()) throw ApiException.metodaNiedozwolona();
        Map<String, String> errors = new LinkedHashMap<>();
        JsonObject body = body(req);
        CreateRequest create = new CreateRequest(text(body, "imieNazwisko", errors), text(body, "email", errors),
                text(body, "telefon", errors), text(body, "haslo", errors), text(body, "rola", errors));
        failOnTypeErrors(errors);
        AdminUser created = users.create(admin, create);
        Json.created(req, resp, created.id(), created);
    }

    @Override
    protected void handlePatch(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser admin = requireAdmin(req);
        int id = memberId(pathSegments(req));
        Map<String, String> errors = new LinkedHashMap<>();
        JsonObject body = body(req);
        UpdateRequest update = new UpdateRequest(bool(body, "zablokowany", errors), text(body, "rola", errors));
        failOnTypeErrors(errors);
        Json.write(resp, 200, users.update(admin, id, update));
    }

    @Override
    protected void handleDelete(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser admin = requireAdmin(req);
        users.delete(admin, memberId(pathSegments(req)));
        Json.write(resp, 204, null);
    }

    /** Re-checks the role on the servlet as well as in {@code ApiSecurityFilter}. */
    private static CurrentUser requireAdmin(HttpServletRequest req) {
        CurrentUser user = Sessions.requireUser(req);
        if (!user.isAdministrator()) throw ApiException.brakUprawnien();
        return user;
    }

    /** Path must be exactly {@code /{id}}; anything else is 404 (non-numeric ids too). */
    private static int memberId(List<String> segments) {
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        return pathInt(segments, 0);
    }

    /** The body must be a JSON object; arrays, strings and numbers are 400 WALIDACJA. */
    private static JsonObject body(HttpServletRequest req) throws Exception {
        JsonElement value = Json.read(req, JsonElement.class);
        if (!value.isJsonObject()) throw ApiException.walidacja("Oczekiwano obiektu JSON.");
        return value.getAsJsonObject();
    }

    private static void failOnTypeErrors(Map<String, String> errors) {
        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe typy pól.", errors);
    }

    /** Optional JSON string; null or absent = not set; any other JSON type is recorded as an error. */
    private static String text(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (value == null || value.isJsonNull()) return null;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) return value.getAsString();
        errors.put(field, "Oczekiwano tekstu.");
        return null;
    }

    /** Optional JSON boolean; null or absent = not set; any other JSON type is recorded as an error. */
    private static Boolean bool(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (value == null || value.isJsonNull()) return null;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) return value.getAsBoolean();
        errors.put(field, "Oczekiwano wartości true lub false.");
        return null;
    }
}
