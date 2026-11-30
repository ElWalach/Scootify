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
        JsonObject body = JsonBody.object(req);
        Map<String, String> errors = new LinkedHashMap<>();
        TaskInput input = new TaskInput(
                JsonBody.text(body, "typ", errors),
                JsonBody.integer(body, "hulajnogaId", errors),
                JsonBody.integer(body, "strefaDocelowaId", errors),
                JsonBody.integers(body, "hulajnogaIds", errors),
                JsonBody.integer(body, "przypisanyId", errors),
                JsonBody.text(body, "priorytet", errors),
                JsonBody.text(body, "notatka", errors));
        JsonBody.failOnTypeErrors(errors);
        Json.write(resp, 201, workflow.createTask(admin, input));
    }

    private static CurrentUser requireAdmin(HttpServletRequest req) {
        CurrentUser user = Sessions.requireUser(req);
        if (!user.isAdministrator()) throw ApiException.brakUprawnien();
        return user;
    }
}
