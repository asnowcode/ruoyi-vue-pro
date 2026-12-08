package cn.iocoder.yudao.module.personnel.util;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.ZoneId;

@Component
public class PersonnelClock {

    public static final ZoneId ZONE = ZoneId.of("Africa/Niamey");
    private final Clock clock;

    public PersonnelClock() {
        this(Clock.system(ZONE));
    }

    public PersonnelClock(Clock clock) {
        this.clock = clock.withZone(ZONE);
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    public LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    public long epochMillis() {
        return clock.millis();
    }

    public Integer ageOn(LocalDate birthDate, LocalDate refDate) {
        return birthDate == null || refDate == null ? null : Period.between(birthDate, refDate).getYears();
    }
}
