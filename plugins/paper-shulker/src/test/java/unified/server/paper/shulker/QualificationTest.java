package unified.server.paper.shulker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.papermc.paper.ServerBuildInfo;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalInt;
import net.kyori.adventure.key.Key;
import org.junit.jupiter.api.Test;

/** SA4: Shulker Access attaches only on the exact qualified Paper builds; every other server says why. */
class QualificationTest {
    private static ServerBuildInfo info(Key brand, String minecraft, OptionalInt build) {
        return new ServerBuildInfo() {
            @Override
            public Key brandId() {
                return brand;
            }

            @Override
            public boolean isBrandCompatible(Key key) {
                return true;
            }

            @Override
            public String brandName() {
                return brand.value();
            }

            @Override
            public String minecraftVersionId() {
                return minecraft;
            }

            @Override
            public String minecraftVersionName() {
                return minecraft;
            }

            @Override
            public OptionalInt buildNumber() {
                return build;
            }

            @Override
            public Instant buildTime() {
                return Instant.EPOCH;
            }

            @Override
            public Optional<String> gitBranch() {
                return Optional.empty();
            }

            @Override
            public Optional<String> gitCommit() {
                return Optional.empty();
            }

            @Override
            public String asString(StringRepresentation representation) {
                return brand.value() + " " + minecraft + " " + build;
            }
        };
    }

    @Test
    void everyQualifiedBuildAttaches() {
        for (int build : new int[] {273, 277, 278}) {
            assertNull(PaperShulkerAccess.incompatibility(info(ServerBuildInfo.BRAND_PAPER_ID, "26.3",
                    OptionalInt.of(build))));
        }
    }

    @Test
    void theBuildsBetweenAndAfterQualifiedOnesAreRefused() {
        for (int build : new int[] {274, 275, 276, 279}) {
            String reason = PaperShulkerAccess.incompatibility(info(ServerBuildInfo.BRAND_PAPER_ID, "26.3",
                    OptionalInt.of(build)));
            assertEquals("Paper 26.3 build " + build + " is not qualified (qualified: [273, 277, 278])", reason);
        }
    }

    @Test
    void everyOtherBuildReleaseOrBrandIsRefusedWithAReason() {
        String earlier = PaperShulkerAccess.incompatibility(info(ServerBuildInfo.BRAND_PAPER_ID, "26.3",
                OptionalInt.of(272)));
        String later = PaperShulkerAccess.incompatibility(info(ServerBuildInfo.BRAND_PAPER_ID, "26.3",
                OptionalInt.of(279)));
        String unknown = PaperShulkerAccess.incompatibility(info(ServerBuildInfo.BRAND_PAPER_ID, "26.3",
                OptionalInt.empty()));
        String release = PaperShulkerAccess.incompatibility(info(ServerBuildInfo.BRAND_PAPER_ID, "26.4",
                OptionalInt.of(273)));
        // A fork is "brand compatible" with Paper, but its patches were never inspected.
        String fork = PaperShulkerAccess.incompatibility(info(Key.key("purpurmc", "purpur"), "26.3",
                OptionalInt.of(273)));
        for (String reason : new String[] {earlier, later, unknown, release, fork}) assertNotNull(reason);
        assertTrue(earlier.contains("272") && later.contains("279") && unknown.contains("unknown"), later);
        assertTrue(release.contains("26.4") && fork.contains("not Paper"), fork);
    }
}
