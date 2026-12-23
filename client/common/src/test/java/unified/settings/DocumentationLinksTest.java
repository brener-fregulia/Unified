package unified.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import unified.settings.ui.DocumentationLinks;

class DocumentationLinksTest {
    @Test
    void featureRouteUsesTheContract() {
        assertEquals(Optional.of(URI.create("https://brener-fregulia.github.io/Unified/pt-BR/features/target_info/")),
                DocumentationLinks.feature("target_info", "pt_br"));
        assertEquals(Optional.of(URI.create("https://brener-fregulia.github.io/Unified/en-US/features/fast_quit/")),
                DocumentationLinks.feature("fast_quit", "en_us"));
    }

    @Test
    void changelogRouteUsesTheContract() {
        assertEquals(URI.create("https://brener-fregulia.github.io/Unified/en-US/changelog/"),
                DocumentationLinks.changelog("en_us"));
        assertEquals(URI.create("https://brener-fregulia.github.io/Unified/pt-BR/changelog/"),
                DocumentationLinks.changelog("PT_BR"));
    }

    @Test
    void unsupportedLanguagesFallBackToEnglish() {
        for (String language : new String[] {"de_de", "pt_pt", "en_gb", "", null}) {
            assertEquals("en-US", DocumentationLinks.locale(language));
        }
    }

    @Test
    void featuresWithoutAPageGetNoLink() {
        assertTrue(DocumentationLinks.feature("inventory_sort", "en_us").isEmpty());
        assertTrue(DocumentationLinks.feature("sample", "en_us").isEmpty());
        assertTrue(DocumentationLinks.feature(null, "en_us").isEmpty());
    }

    @Test
    void documentedFeaturesMatchTheWebsiteCatalog() throws IOException {
        String source = Files.readString(Path.of(System.getProperty("unified.website.features")));
        Matcher m = Pattern.compile("feature\\('([a-z_]+)'").matcher(source);
        Set<String> website = new TreeSet<>();
        while (m.find()) {
            website.add(m.group(1));
        }
        assertEquals(website, new TreeSet<>(DocumentationLinks.DOCUMENTED_FEATURES));
    }
}
