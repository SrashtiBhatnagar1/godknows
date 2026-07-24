package com.example.Casata_Airlines.DTO;

import lombok.Data;

@Data
public class BookingRequest {
    private Long userId;

    private Long flightId;

    private Long seatId;

}
