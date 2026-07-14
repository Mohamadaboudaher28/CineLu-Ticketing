package edu.lu.cinelu.booking.controller;

import edu.lu.cinelu.booking.domain.SeatSnapshot;
import edu.lu.cinelu.booking.service.CinemaHall;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/seats")
public class SeatController {

    private final CinemaHall cinemaHall;

    public SeatController(
            CinemaHall cinemaHall
    ) {
        this.cinemaHall = cinemaHall;
    }

    @GetMapping
    public List<SeatSnapshot> getAllSeats(

            @RequestParam(
                    defaultValue = "last-horizon-1830"
            )
            String screeningId
    ) {
        return cinemaHall.getAllSeats(
                screeningId
        );
    }
}