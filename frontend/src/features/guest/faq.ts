/** FAQ content shared by the home page (4 selected questions) and `/pomoc` (all topics). */

export type FaqTopicId = 'wypozyczanie' | 'oplaty' | 'parkowanie' | 'usterki' | 'konto'

export type FaqEntry = { id: string; pytanie: string; odpowiedz: string }
export type FaqTopic = { id: FaqTopicId; tytul: string; pytania: FaqEntry[] }

export const FAQ_TOPICS: FaqTopic[] = [
  {
    id: 'wypozyczanie',
    tytul: 'Wypożyczanie',
    pytania: [
      {
        id: 'jak-wypozyczyc',
        pytanie: 'Jak wypożyczyć hulajnogę?',
        odpowiedz:
          'Znajdź wolną hulajnogę na mapie, zeskanuj kod QR na kierownicy i ruszaj. Odblokowanie trwa kilka sekund, a przejazd rozliczamy z Twojego portfela.',
      },
      {
        id: 'rezerwacja',
        pytanie: 'Czy mogę zarezerwować hulajnogę z wyprzedzeniem?',
        odpowiedz:
          'Tak. Wybraną hulajnogę możesz zarezerwować w aplikacji, a my zatrzymamy ją dla Ciebie na krótki czas. Jeśli nie odblokujesz jej w tym czasie, rezerwacja wygaśnie.',
      },
      {
        id: 'wiek',
        pytanie: 'Kto może jeździć hulajnogami Scootify?',
        odpowiedz:
          'Z hulajnóg mogą korzystać osoby pełnoletnie z założonym kontem. Jeździsz na własną odpowiedzialność i zgodnie z przepisami ruchu drogowego.',
      },
    ],
  },
  {
    id: 'oplaty',
    tytul: 'Opłaty',
    pytania: [
      {
        id: 'koszt-przejazdu',
        pytanie: 'Ile kosztuje przejazd?',
        odpowiedz:
          'Zapłacisz za każdą rozpoczętą minutę jazdy plus jednorazową opłatę za odblokowanie. Jeśli jeździsz częściej, wybierz pakiet minut lub abonament – aktualne ceny znajdziesz w cenniku.',
      },
      {
        id: 'doladowanie',
        pytanie: 'Jak doładować portfel?',
        odpowiedz:
          'Wejdź w zakładkę Portfel w aplikacji, wybierz kwotę i potwierdź płatność. Środki są dostępne od razu.',
      },
      {
        id: 'pakiety',
        pytanie: 'Co się dzieje z niewykorzystanymi minutami z pakietu?',
        odpowiedz:
          'Minuty z pakietu są ważne przez czas podany w ofercie. Po tym terminie wygasają, więc wybierz pakiet dopasowany do tego, ile naprawdę jeździsz.',
      },
    ],
  },
  {
    id: 'parkowanie',
    tytul: 'Parkowanie',
    pytania: [
      {
        id: 'gdzie-parkowac',
        pytanie: 'Gdzie mogę zaparkować?',
        odpowiedz:
          'Zakończ przejazd w strefie parkowania zaznaczonej na mapie. Zaparkuj tak, by nie blokować chodnika, wejść do budynków ani przejść dla pieszych.',
      },
      {
        id: 'poza-strefa',
        pytanie: 'Co się stanie, jeśli zaparkuję poza strefą?',
        odpowiedz:
          'Aplikacja nie pozwoli Ci zakończyć wypożyczenia poza strefą parkowania. Wróć do najbliższej strefy – zobaczysz ją na mapie.',
      },
      {
        id: 'obszar-dzialania',
        pytanie: 'Czy mogę wyjechać poza obszar działania?',
        odpowiedz:
          'Możesz, ale wypożyczenie zakończysz dopiero po powrocie na obszar działania. Granice obszaru zobaczysz na mapie.',
      },
    ],
  },
  {
    id: 'usterki',
    tytul: 'Usterki',
    pytania: [
      {
        id: 'uszkodzona',
        pytanie: 'Co zrobić, gdy hulajnoga jest uszkodzona?',
        odpowiedz:
          'Zatrzymaj się w bezpiecznym miejscu, zakończ przejazd i zgłoś usterkę w aplikacji. Nasz serwis zajmie się hulajnogą, a Ty możesz wybrać inną.',
      },
      {
        id: 'nie-odblokowuje',
        pytanie: 'Hulajnoga nie chce się odblokować – co teraz?',
        odpowiedz:
          'Zeskanuj kod QR jeszcze raz i sprawdź, czy masz zasięg. Jeśli to nie pomoże, wybierz inną hulajnogę i zgłoś problem.',
      },
      {
        id: 'wypadek',
        pytanie: 'Co zrobić po wypadku lub kolizji?',
        odpowiedz:
          'Najpierw zadbaj o bezpieczeństwo własne i innych, w razie potrzeby wezwij służby. Potem zakończ przejazd i opisz zdarzenie w zgłoszeniu.',
      },
    ],
  },
  {
    id: 'konto',
    tytul: 'Konto',
    pytania: [
      {
        id: 'zalozenie-konta',
        pytanie: 'Jak założyć konto?',
        odpowiedz:
          'Kliknij „Załóż konto”, podaj login, adres e-mail i hasło. Po rejestracji możesz od razu doładować portfel i wypożyczyć pierwszą hulajnogę.',
      },
      {
        id: 'reset-hasla',
        pytanie: 'Zapomniałem hasła – jak je odzyskać?',
        odpowiedz:
          'Napisz do nas przez formularz kontaktowy lub na kontakt@scootify.pl z adresu e-mail przypisanego do konta, a pomożemy Ci odzyskać dostęp.',
      },
      {
        id: 'usuniecie-konta',
        pytanie: 'Czy mogę usunąć swoje konto?',
        odpowiedz:
          'Tak. Skontaktuj się z nami, a po rozliczeniu ostatnich przejazdów usuniemy Twoje konto i dane.',
      },
    ],
  },
]

/** Ids of the four questions shown on the home page (order matters). */
export const HOME_FAQ_IDS = [
  'jak-wypozyczyc',
  'koszt-przejazdu',
  'gdzie-parkowac',
  'uszkodzona',
] as const

const ALL_ENTRIES = FAQ_TOPICS.flatMap((t) => t.pytania)

export const HOME_FAQ: FaqEntry[] = HOME_FAQ_IDS.map((id) => {
  const entry = ALL_ENTRIES.find((e) => e.id === id)
  if (!entry) throw new Error(`Unknown FAQ id: ${id}`)
  return entry
})
