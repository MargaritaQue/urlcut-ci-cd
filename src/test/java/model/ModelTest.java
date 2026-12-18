package model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import service.CodeGenerator;
import service.LinkRules;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelTest {
    private final LinkRules rules = new LinkRules(Duration.ofDays(1), 3, 20, 7, "https://urlcut.test/");

    @Test
    void usersKeepTheirOwnUuid() {
        User first = new User("Рита");
        assertEquals(first.getId(), first.getId());
        assertNotEquals(first.getId(), new User("Рита").getId());
    }

    @Test
    void lastClickIsCountedOnlyOnce() {
        Url link = new Url(new User("М"), URI.create("https://example.org"), "abc", 2, 1, Instant.EPOCH);
        link.registerClick();
        assertEquals(2, link.getClickCount());
        assertThrows(IllegalArgumentException.class, link::registerClick);
        assertEquals(2, link.getClickCount());
    }

    @ParameterizedTest
    @ValueSource(strings = {"пример", "ftp://example.org/x", "https://", "javascript:alert(1)",
            "http://u:p@example.org", "https://example.org:99999", "https://exa mple.org"})
    void rejectsInvalidWebAddresses(String address) {
        assertThrows(IllegalArgumentException.class, () -> LinkRules.webAddress(address));
    }

    @Test
    void preservesPathQueryAndFragment() {
        String address = "https://example.org:8443/a/b?q=1#section";
        assertEquals(address, LinkRules.webAddress(address).toString());
    }

    @Test
    void recognizesAliasOrCode() {
        assertEquals("Ab12", rules.codeOf("Ab12"));
        assertEquals("Ab12", rules.codeOf("https://urlcut.test/Ab12"));
        assertThrows(IllegalArgumentException.class, () -> rules.codeOf("https://other.test/Ab12"));
    }

    @Test
    void validatesLimitBoundaries() {
        assertEquals(1, rules.checkedLimit(1));
        assertEquals(20, rules.checkedLimit(20));
        assertThrows(IllegalArgumentException.class, () -> rules.checkedLimit(0));
        assertThrows(IllegalArgumentException.class, () -> rules.checkedLimit(21));
    }

    @Test
    void generatorUsesConfiguredLengthAndAlphabet() {
        assertTrue(new CodeGenerator(9).get().matches("[A-Za-z0-9]{9}"));
    }
}
