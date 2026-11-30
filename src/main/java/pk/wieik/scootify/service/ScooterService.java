package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.Page;
import pk.wieik.scootify.api.PageRequest;
import pk.wieik.scootify.repository.ScooterQuery;
import pk.wieik.scootify.repository.ScooterRepository;
import pk.wieik.scootify.repository.ScooterRepository.CatalogRow;
import pk.wieik.scootify.repository.ScooterRepository.Visibility;

import java.sql.SQLException;
import java.util.List;

/** Public scooter catalog: maps repository rows to the API representation. */
public class ScooterService {
    public record Model(int id, String producent, String nazwa, int maxPredkosc) {}

    public record Strefa(int id, String nazwa, String typ) {}

    /** {@code odleglosc} (meters) is only non-null when the search had a reference point. */
    public record Scooter(int id, String kodQr, String status, int bateria, double szerokosc, double dlugosc,
                          double zasiegKm, Model model, Strefa strefa, Integer odleglosc) {}

    public record ScooterDetail(int id, String kodQr, String status, int bateria, double szerokosc, double dlugosc,
                                double zasiegKm, Model model, Strefa strefa,
                                String numerSeryjny, String dataZakupu, boolean online) {}

    private final ScooterRepository repository;

    public ScooterService() {
        this(new ScooterRepository());
    }

    public ScooterService(ScooterRepository repository) {
        this.repository = repository;
    }

    public Page<Scooter> search(ScooterQuery query, Visibility visibility) throws SQLException {
        var result = repository.search(query, visibility);
        List<Scooter> items = result.rows().stream().map(ScooterService::toScooter).toList();
        return Page.of(items, new PageRequest(query.strona(), query.liczba()), result.total());
    }

    /** 404 NIE_ZNALEZIONO for unknown ids and for scooters hidden from the caller. */
    public ScooterDetail get(int id, Visibility visibility) throws SQLException {
        return repository.findById(id, visibility).map(ScooterService::toDetail)
                .orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono hulajnogi."));
    }

    /** Remaining range: model range scaled by the battery level, one decimal place. */
    static double zasiegKm(CatalogRow row) {
        return Math.round(row.zasiegKm() * row.bateria() / 10.0) / 10.0;
    }

    private static Model model(CatalogRow r) {
        return new Model(r.modelId(), r.producent(), r.modelNazwa(), r.maxPredkosc());
    }

    private static Strefa strefa(CatalogRow r) {
        return new Strefa(r.strefaId(), r.strefaNazwa(), r.strefaTyp());
    }

    private static Scooter toScooter(CatalogRow r) {
        return new Scooter(r.id(), r.kodQr(), r.status(), r.bateria(), r.szerokosc(), r.dlugosc(), zasiegKm(r),
                model(r), strefa(r), r.odleglosc());
    }

    private static ScooterDetail toDetail(CatalogRow r) {
        return new ScooterDetail(r.id(), r.kodQr(), r.status(), r.bateria(), r.szerokosc(), r.dlugosc(), zasiegKm(r),
                model(r), strefa(r), r.numerSeryjny(), r.dataZakupu(), r.online());
    }
}
