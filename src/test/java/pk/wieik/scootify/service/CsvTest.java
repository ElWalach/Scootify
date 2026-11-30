package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CsvTest {
    @Test
    void guardPrefixesFormulaTriggers() {
        for (String trigger : new String[] {"=1+1", "+48 123", "-5", "@SUM(A1)", "\tx", "\rx"}) {
            assertEquals("'" + trigger, Csv.guard(trigger));
        }
        assertEquals("Anna", Csv.guard("Anna"));
        assertEquals("a=b", Csv.guard("a=b"));
        assertEquals("", Csv.guard(null));
        assertEquals("", Csv.guard(""));
    }

    @Test
    void cellQuotesSeparatorsQuotesAndLineBreaks() {
        assertEquals("plain", Csv.cell("plain"));
        assertEquals("\"a;b\"", Csv.cell("a;b"));
        assertEquals("\"say \"\"hi\"\"\"", Csv.cell("say \"hi\""));
        assertEquals("\"two\nlines\"", Csv.cell("two\nlines"));
        assertEquals("a,b", Csv.cell("a,b")); // comma is not the separator
    }

    @Test
    void guardIsAppliedBeforeQuoting() {
        assertEquals("\"'=A;B\"", Csv.cell("=A;B"));
        // a leading CR is guarded and then quoted because it is a line break
        assertEquals("\"'\rx\"", Csv.cell("\rx"));
    }

    @Test
    void lineUsesSemicolonAndCrlf() {
        assertEquals("a;\"b;c\";d\r\n", Csv.line(List.of("a", "b;c", "d")));
    }
}
