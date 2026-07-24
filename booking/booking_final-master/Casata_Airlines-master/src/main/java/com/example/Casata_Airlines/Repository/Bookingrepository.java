package com.example.Casata_Airlines.Repository;

import com.example.Casata_Airlines.Entity.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface Bookingrepository extends JpaRepository<Booking,Long> {
}
