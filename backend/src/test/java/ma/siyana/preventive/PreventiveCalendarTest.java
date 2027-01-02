package ma.siyana.preventive;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PreventiveCalendarTest {
    @Test
    void PRE01_initialCursorUsesSiteCreationDay() {
        LocalDate day = PreventivePlans.siteDay(Instant.parse("2026-08-09T23:30:00Z"));
        assertThat(day).isEqualTo(LocalDate.of(2026, 8, 10));
        assertThat(PreventivePlans.firstDate(LocalDate.of(1, 1, 1), 1, day)).isEqualTo(day);
        assertThat(PreventivePlans.firstDate(day.minusDays(8), 3, day)).isEqualTo(day.plusDays(1));
        assertThat(PreventivePlans.firstDate(day, 3, day)).isEqualTo(day);
        assertThat(PreventivePlans.firstDate(day.plusDays(2), 3, day)).isEqualTo(day.plusDays(2));
        assertThat(PreventivePlans.firstDate(day.minusDays(1), Integer.MAX_VALUE, day)).isNull();
    }
}
