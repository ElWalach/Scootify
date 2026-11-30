package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.ReportWorkflowService;
import pk.wieik.scootify.service.ReportWorkflowService.TaskInput;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * {@code GET /api/admin/tasks?status=&typ=&strona=&liczba=} (paged list) and {@code POST /api/admin/tasks} (manual
 * service task, 201). Administrator only ({@link ApiSecurityFilter} and this servlet).
 */
@WebServlet({"/api/admin/tasks", "/api/admin/tasks/*"})
public class AdminTasksServlet extends ApiServlet {
    private final ReportWorkflowService workflow = new ReportWorkflowService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser admin = requireAdmin(req);
        if (!pathSegments(req).isEmpty()) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        Json.write(resp, 200, workflow.listTasks(admin, req.getParameter("status"), req.getParameter("typ"),
                PageRequest.from(req)));
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser admin = requireAdmin(req);
        if (!pathSegments(req).isEmpty()) throw ApiException.metodaNiedozwolona();
        JsonObject body = BodyFields.object(req);
        Map<String, String> errors = new LinkedHashMap<>();
        TaskInput input = new TaskInput(
                BodyFields.text(body, "typ", errors),
                BodyFields.integer(body, "hulajnogaId", errors),
                BodyFields.integer(body, "strefaDocelowaId", errors),
                BodyFields.integers(body, "hulajnogaIds", errors),
                BodyFields.integer(body, "przypisanyId", errors),
                BodyFields.text(body, "priorytet", errors),
                BodyFields.text(body, "notatka", errors));
        BodyFields.failOnTypeErrors(errors);
        Json.write(resp, 201, workflow.createTask(admin, input));
    }

    private static CurrentUser requireAdmin(HttpServletRequest req) {
        CurrentUser user = Sessions.requireUser(req);
        if (!user.isAdministrator()) throw ApiException.brakUprawnien();
        return user;
    }
}
