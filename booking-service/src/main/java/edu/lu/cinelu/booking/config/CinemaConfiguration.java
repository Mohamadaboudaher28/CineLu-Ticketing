package edu.lu.cinelu.booking.config;

import edu.lu.cinelu.booking.executor.BookingExecutor;
import edu.lu.cinelu.booking.service.CinemaHall;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

@Configuration
public class CinemaConfiguration {

    @Bean
    public CinemaHall cinemaHall() {

        List<String> screeningIds = List.of(
                "last-horizon-1830",
                "summer-beirut-2015",
                "midnight-evidence-2200"
        );

        List<String> seatIds = List.of(
                "A1", "A2", "A3", "A4", "A5",
                "B1", "B2", "B3", "B4", "B5",
                "C1", "C2", "C3", "C4", "C5"
        );

        return new CinemaHall(
                screeningIds,
                seatIds,
                Duration.ofMinutes(5)
        );
    }

    @Bean
    public BookingExecutor bookingExecutor() {
        return new BookingExecutor();
    }
}