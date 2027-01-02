package ma.siyana.preventive;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class PreventiveDeadlineTest {
    @Test
    void PRE04_calendarDeadlinePreservesTheSiteDate() {
        var zone = ZoneId.of("Africa/Casablanca");
        assertThat(PreventivePlans.deadline(LocalDate.of(2026, 8, 10)).toInstant())
                .isEqualTo(Instant.parse("2026-08-10T22:59:00Z"));
        // The local day is 23 hours when Morocco restores UTC+1.
        var day = LocalDate.of(2026, 3, 22);
        var deadline = PreventivePlans.deadline(day);
        assertThat(deadline.atZoneSameInstant(zone).toLocalDate()).isEqualTo(day);
        assertThat(deadline.atZoneSameInstant(zone).toLocalTime()).isEqualTo(LocalTime.of(23, 59));
        assertThat(deadline.toInstant()).isEqualTo(Instant.parse("2026-03-22T22:59:00Z"));
        assertThat(Instant.parse("2026-03-22T22:58:59Z").isAfter(deadline.toInstant())).isFalse();
        assertThat(Instant.parse("2026-03-22T22:59:00Z").isAfter(deadline.toInstant())).isFalse();
        assertThat(Instant.parse("2026-03-22T22:59:01Z").isAfter(deadline.toInstant())).isTrue();
    }
}
