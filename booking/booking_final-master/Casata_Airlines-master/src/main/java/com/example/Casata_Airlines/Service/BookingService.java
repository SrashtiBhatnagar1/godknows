package com.example.Casata_Airlines.Service;
import com.example.Casata_Airlines.Client.AuthClient;
import com.example.Casata_Airlines.DTO.UserDTO;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import com.example.Casata_Airlines.Client.FlightClient;
import com.example.Casata_Airlines.DTO.BookingRequest;
import com.example.Casata_Airlines.DTO.BookingResponse;
import com.example.Casata_Airlines.DTO.FlightDTO;
import com.example.Casata_Airlines.Entity.Booking;
import com.example.Casata_Airlines.Entity.Seat;
import com.example.Casata_Airlines.Entity.User;
import com.example.Casata_Airlines.Enum.BookingStatus;
import com.example.Casata_Airlines.Exception.*;
import com.example.Casata_Airlines.Mapper.BookingMapper;
import com.example.Casata_Airlines.Repository.Bookingrepository;
import com.example.Casata_Airlines.Repository.SeatRepository;
import com.example.Casata_Airlines.Repository.UserRepository;
import feign.FeignException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class BookingService {

    private final Bookingrepository bookingRepository;
    private final FlightClient flightClient;
    private final UserRepository userRepository;
    private final SeatRepository seatRepository;
    private final BookingMapper bookingMapper;
    private final AuthClient authClient;

    public BookingService(
            Bookingrepository bookingRepository,
            FlightClient flightClient,
            UserRepository userRepository,
            SeatRepository seatRepository,
            BookingMapper bookingMapper,
            AuthClient authClient) {

        this.bookingRepository = bookingRepository;
        this.flightClient = flightClient;
        this.userRepository = userRepository;
        this.seatRepository = seatRepository;
        this.bookingMapper = bookingMapper;
        this.authClient = authClient;
    }

    @Transactional
    public BookingResponse createBooking(BookingRequest request) {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        String email = authentication.getName();

        UserDTO userDTO =
                authClient.getUserByEmail(email);

        User user = userRepository
                .findById(Long.valueOf(userDTO.getEmail()))
                .orElseThrow(() ->
                        new UserNotFoundException(
                                "User not found"));


        FlightDTO flight = fetchFlight(request.getFlightId());

        Seat seat = seatRepository
                .findById(request.getSeatId())
                .orElseThrow(() ->
                        new SeatNotFoundException("Seat not found"));

        if (seat.isBooked()) {
            throw new SeatAlreadyBookedException(
                    "Seat is already booked");
        }

        if (flight.getAvailableSeats() == null
                || flight.getAvailableSeats() <= 0) {
            throw new RuntimeException(
                    "No seats available");
        }

        // Decrement seat count on FlightSearch first; if this fails we
        // never touch the seat or create the booking.
        decrementFlightSeats(flight.getId());

        seat.setBooked(true);
        seatRepository.save(seat);

        Booking booking = Booking.builder()
                .user(user)
                .flightId(flight.getId())
                .flightNumber(flight.getFlightNumber())
                .seat(seat)
                .bookingStatus(
                        BookingStatus.CONFIRMED)
                .bookingTime(
                        LocalDateTime.now())
                .bookingRefernce(
                        "CASA" + System.currentTimeMillis())
                .build();

        Booking savedBooking =
                bookingRepository.save(booking);

        return bookingMapper.toResponse(savedBooking);
    }

    @Transactional(readOnly = true)
    public BookingResponse getBookingById(Long id) {

        Booking booking = bookingRepository
                .findById(id)
                .orElseThrow(() ->
                        new BookingNotFoundException(
                                "Booking not found with id : " + id));

        return bookingMapper.toResponse(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getAllBookings() {

        return bookingRepository.findAll()
                .stream()
                .map(bookingMapper::toResponse)
                .toList();
    }

    @Transactional
    public void deleteBooking(Long id) {

        Booking booking = bookingRepository
                .findById(id)
                .orElseThrow(() ->
                        new BookingNotFoundException(
                                "Booking not found with id : " + id));

        Seat seat = booking.getSeat();

        seat.setBooked(false);

        seatRepository.save(seat);

        // Return the seat to FlightSearch's inventory.
        incrementFlightSeats(booking.getFlightId());

        bookingRepository.delete(booking);
    }

    private FlightDTO fetchFlight(Long flightId) {

        try {
            return flightClient.getFlightById(flightId);
        } catch (FeignException.NotFound ex) {
            throw new FlightNotFoundException(
                    "Flight not found with id: " + flightId);
        }
    }

    private void decrementFlightSeats(Long flightId) {

        try {
            flightClient.adjustSeats(flightId, -1);
        } catch (FeignException.NotFound ex) {
            throw new FlightNotFoundException(
                    "Flight not found with id: " + flightId);
        } catch (FeignException.BadRequest ex) {
            throw new RuntimeException(
                    "No seats available");
        }
    }

    private void incrementFlightSeats(Long flightId) {

        try {
            flightClient.adjustSeats(flightId, 1);
        } catch (FeignException.NotFound ex) {
            throw new FlightNotFoundException(
                    "Flight not found with id: " + flightId);
        }
    }
}
