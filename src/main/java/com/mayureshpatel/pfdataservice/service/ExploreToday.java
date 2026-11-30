package com.mayureshpatel.pfdataservice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Component
@RequiredArgsConstructor
public class ExploreToday {

    private static final long MAX_DRIFT_DAYS = 1;

    private final Clock clock;

    public LocalDate resolve(LocalDate requested) {
        LocalDate server = LocalDate.now(clock);
        if (requested == null) {
            return server;
        }
        if (Math.abs(ChronoUnit.DAYS.between(server, requested)) > MAX_DRIFT_DAYS) {
            throw new IllegalArgumentException("The today date " + requested + " is not within a day of the server's date " + server);
        }
        return requested;
    }
}
