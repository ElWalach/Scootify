package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import pk.wieik.scootify.repository.ContactRepository;
import pk.wieik.scootify.service.ContactValidator;

/** {@code POST /api/contact} – public contact form, rate-limited per session. */
@WebServlet("/api/contact")
public class ContactServlet extends ApiServlet {
    static final String LIMITER_ATTRIBUTE = "contactLimiter";
    static final int MAX_PER_HOUR = 5;
    static final long WINDOW_MILLIS = 60L * 60 * 1000;

    public record ContactRequest(String imie, String email, String wiadomosc) {}

    public record Created(int id) {}

    private final ContactRepository contacts = new ContactRepository();

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        ContactRequest body = Json.read(req, ContactRequest.class);
        ContactValidator.Contact contact = ContactValidator.validate(body.imie(), body.email(), body.wiadomosc());

        // Only valid submissions count towards the limit.
        if (!limiter(req.getSession(true)).tryAcquire(System.currentTimeMillis())) {
            throw ApiException.zaDuzoZapytan("Wysłano zbyt wiele wiadomości. Spróbuj ponownie za jakiś czas.");
        }
        int id = contacts.create(contact.imie(), contact.email(), contact.wiadomosc());
        Json.write(resp, 201, new Created(id));
    }

    private static SlidingWindowLimiter limiter(HttpSession session) {
        synchronized (session) {
            SlidingWindowLimiter limiter = (SlidingWindowLimiter) session.getAttribute(LIMITER_ATTRIBUTE);
            if (limiter == null) {
                limiter = new SlidingWindowLimiter(MAX_PER_HOUR, WINDOW_MILLIS);
                session.setAttribute(LIMITER_ATTRIBUTE, limiter);
            }
            return limiter;
        }
    }
}
