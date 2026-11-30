/** Static Regulamin (terms of service) shown on `/pomoc#regulamin`. Each paragraph is rendered as a numbered point. */

export type TermsSection = { id: string; tytul: string; punkty: string[] }

export const TERMS: TermsSection[] = [
  {
    id: 'postanowienia-ogolne',
    tytul: '§1. Postanowienia ogólne',
    punkty: [
      'Regulamin określa zasady korzystania z usługi wynajmu hulajnóg elektrycznych Scootify, świadczonej przez aplikację internetową.',
      'Z usługi mogą korzystać wyłącznie osoby pełnoletnie, które założyły konto i zaakceptowały Regulamin.',
      'Korzystanie z usługi oznacza akceptację Regulaminu oraz cennika obowiązującego w chwili wypożyczenia.',
      'Kontakt z obsługą jest możliwy pod adresem kontakt@scootify.pl oraz przez formularz na stronie Pomoc.',
    ],
  },
  {
    id: 'konto',
    tytul: '§2. Rejestracja i konto użytkownika',
    punkty: [
      'Aby wypożyczyć hulajnogę, należy założyć konto i podać prawdziwe dane.',
      'Użytkownik odpowiada za zachowanie poufności hasła i nie udostępnia konta osobom trzecim.',
      'Konto może zostać zablokowane w razie naruszenia Regulaminu, w tym zalegania z opłatami lub korzystania z hulajnogi niezgodnie z przeznaczeniem.',
      'Użytkownik może w każdej chwili poprosić o usunięcie konta; usuniemy je po rozliczeniu ostatnich przejazdów.',
    ],
  },
  {
    id: 'wypozyczanie-i-parkowanie',
    tytul: '§3. Zasady wypożyczania i parkowania',
    punkty: [
      'Wypożyczenie rozpoczyna się w chwili odblokowania hulajnogi po zeskanowaniu kodu QR i trwa do zakończenia przejazdu w aplikacji.',
      'Użytkownik jeździ zgodnie z przepisami ruchu drogowego, z prędkością dostosowaną do warunków, i porusza się wyłącznie po obszarze działania.',
      'Przejazd można zakończyć tylko w strefie parkowania wskazanej na mapie. Hulajnogę należy zaparkować tak, by nie utrudniała ruchu pieszych i pojazdów.',
      'Na jednej hulajnodze może jechać wyłącznie jedna osoba.',
    ],
  },
  {
    id: 'oplaty',
    tytul: '§4. Opłaty i rozliczenia',
    punkty: [
      'Opłaty wynikają z aktualnego cennika: opłata za odblokowanie oraz stawka za każdą rozpoczętą minutę jazdy, pakiet minut lub abonament.',
      'Zakończenie przejazdu poza strefą parkowania wiąże się z opłatą dodatkową w wysokości 20 zł.',
      'Opłaty pobieramy z portfela użytkownika. Brak środków może skutkować blokadą możliwości kolejnych wypożyczeń.',
      'Nie pobieramy żadnych innych opłat niż wymienione w cenniku i w niniejszym paragrafie.',
    ],
  },
  {
    id: 'usterki',
    tytul: '§5. Zgłaszanie usterek i odpowiedzialność',
    punkty: [
      'Użytkownik zgłasza zauważone usterki w aplikacji, najlepiej wraz ze zdjęciem. Uszkodzoną hulajnogę należy wycofać z użytkowania.',
      'Użytkownik odpowiada za szkody powstałe z jego winy, w tym za uszkodzenie, zniszczenie lub utratę hulajnogi.',
      'Scootify nie odpowiada za szkody wynikające z używania hulajnogi niezgodnie z Regulaminem lub przepisami prawa.',
      'Reklamacje można składać na adres kontakt@scootify.pl w ciągu 14 dni od zdarzenia; odpowiadamy w ciągu 14 dni od ich otrzymania.',
    ],
  },
]
