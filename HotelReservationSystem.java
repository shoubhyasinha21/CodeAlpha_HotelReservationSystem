import java.io.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
enum Category {
    STANDARD, DELUXE, SUITE
}
class Room {
    private final int id;
    private final Category category;
    private final double pricePerNight; 
    public Room(int id, Category category, double pricePerNight) {
        this.id = id;
        this.category = category;
        this.pricePerNight = pricePerNight;
    }
    public int getId() { return id; }
    public Category getCategory() { return category; }
    public double getPricePerNight() { return pricePerNight; }
    @Override
    public String toString() {
        return String.format("Room{id=%d, category=%s, pricePerNight=%.2f}", id, category, pricePerNight);
    }
}
enum BookingStatus {
    CONFIRMED, CANCELLED, PAYMENT_FAILED
}
class Booking {
    private final int bookingId;
    private final int roomId;
    private final String guestName;
    private final LocalDate checkIn;
    private final LocalDate checkOut;
    private final double amount;
    private BookingStatus status;

    public Booking(int bookingId, int roomId, String guestName, LocalDate checkIn, LocalDate checkOut, double amount, BookingStatus status) {
        this.bookingId = bookingId;
        this.roomId = roomId;
        this.guestName = guestName;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.amount = amount;
        this.status = status;
    }

    public int getBookingId() { return bookingId; }
    public int getRoomId() { return roomId; }
    public String getGuestName() { return guestName; }
    public LocalDate getCheckIn() { return checkIn; }
    public LocalDate getCheckOut() { return checkOut; }
    public double getAmount() { return amount; }
    public BookingStatus getStatus() { return status; }
    public void setStatus(BookingStatus status) { this.status = status; }

    public boolean overlaps(LocalDate start, LocalDate end) {
        return (checkIn.isBefore(end) || checkIn.equals(end)) && (checkOut.isAfter(start) || checkOut.equals(start));
    }
    public String toCsv() {
        return String.join(",",
            String.valueOf(bookingId),
            String.valueOf(roomId),
            escapeCsv(guestName),
            checkIn.toString(),
            checkOut.toString(),
            String.format(Locale.US, "%.2f", amount),
            status.name()
        );
    }
    private String escapeCsv(String s) {
        if (s.contains(",") || s.contains("\n") || s.contains("\r") || s.contains("\"")) {
            String escaped = s.replace("\"", "\"\"");
            return "\"" + escaped + "\"";
        }
        return s;
    }
    public static Booking fromCsv(String line) {
        List<String> parts = new ArrayList<>();
        boolean inQuotes = false;
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
                continue;
            }
            if (c == ',' && !inQuotes) {
                parts.add(cur.toString());
                cur.setLength(0);
                continue;
            }
            cur.append(c);
        }
        parts.add(cur.toString());
        if (parts.size() < 7) return null;
        try {
            int bookingId = Integer.parseInt(parts.get(0));
            int roomId = Integer.parseInt(parts.get(1));
            String guestName = parts.get(2);
            LocalDate checkIn = LocalDate.parse(parts.get(3));
            LocalDate checkOut = LocalDate.parse(parts.get(4));
            double amount = Double.parseDouble(parts.get(5));
            BookingStatus status = BookingStatus.valueOf(parts.get(6));
            return new Booking(bookingId, roomId, guestName, checkIn, checkOut, amount, status);
        } catch (Exception e) {
            return null;
        }
    }
    @Override
    public String toString() {
        return String.format("Booking{id=%d, room=%d, guest='%s', %s to %s, amount=%.2f, status=%s}",
            bookingId, roomId, guestName, checkIn, checkOut, amount, status);
    }
}
class Hotel {
    private final List<Room> rooms = new ArrayList<>();

    public Hotel() {
        rooms.add(new Room(1, Category.STANDARD, 2500));
        rooms.add(new Room(2, Category.STANDARD, 2500));
        rooms.add(new Room(3, Category.DELUXE, 4000));
        rooms.add(new Room(4, Category.DELUXE, 4200));
        rooms.add(new Room(5, Category.SUITE, 8000));
    }
    public List<Room> getRooms() { return Collections.unmodifiableList(rooms); }
    public Optional<Room> findRoomById(int id) {
        return rooms.stream().filter(r -> r.getId() == id).findFirst();
    }
    public List<Room> searchAvailable(Category category, LocalDate start, LocalDate end, List<Booking> existingBookings) {
        List<Room> candidates = new ArrayList<>();
        for (Room r : rooms) {
            if (r.getCategory() != category) continue;
            boolean occupied = false;
            for (Booking b : existingBookings) {
                if (b.getRoomId() == r.getId() && b.getStatus() == BookingStatus.CONFIRMED && b.overlaps(start, end.minusDays(1))) {
                    occupied = true; break;
                }
            }
            if (!occupied) candidates.add(r);
        }
        return candidates;
    }
}
class BookingManager {
    private final File storageFile = new File("bookings.csv");
    private final List<Booking> bookings = new ArrayList<>();
    private final AtomicInteger nextId = new AtomicInteger(1);

    public BookingManager() {
        load();
    }
    private void load() {
        if (!storageFile.exists()) return;
        try (BufferedReader r = new BufferedReader(new FileReader(storageFile))) {
            String line;
            while ((line = r.readLine()) != null) {
                Booking b = Booking.fromCsv(line);
                if (b != null) {
                    bookings.add(b);
                    nextId.set(Math.max(nextId.get(), b.getBookingId() + 1));
                }
            }
        } catch (IOException e) {
            System.err.println("Warning: could not load bookings.csv: " + e.getMessage());
        }
    }
    private void persist() {
        try (PrintWriter w = new PrintWriter(new FileWriter(storageFile, false))) {
            for (Booking b : bookings) {
                w.println(b.toCsv());
            }
        } catch (IOException e) {
            System.err.println("Error writing bookings.csv: " + e.getMessage());
        }
    }
    public List<Booking> getAllBookings() { return Collections.unmodifiableList(bookings); }
    public List<Booking> getBookingsForRoom(int roomId) {
        List<Booking> list = new ArrayList<>();
        for (Booking b : bookings) if (b.getRoomId() == roomId && b.getStatus() == BookingStatus.CONFIRMED) list.add(b);
        return list;
    }
    public Booking createBooking(int roomId, String guestName, LocalDate checkIn, LocalDate checkOut, double amount) {
        int id = nextId.getAndIncrement();
        Booking b = new Booking(id, roomId, guestName, checkIn, checkOut, amount, BookingStatus.CONFIRMED);
        bookings.add(b);
        persist();
        return b;
    }
    public void addPaymentFailedBooking(int roomId, String guestName, LocalDate checkIn, LocalDate checkOut, double amount) {
        int id = nextId.getAndIncrement();
        Booking b = new Booking(id, roomId, guestName, checkIn, checkOut, amount, BookingStatus.PAYMENT_FAILED);
        bookings.add(b);
        persist();
    }
    public boolean cancelBooking(int bookingId) {
        for (Booking b : bookings) {
            if (b.getBookingId() == bookingId) {
                if (b.getStatus() == BookingStatus.CONFIRMED) {
                    b.setStatus(BookingStatus.CANCELLED);
                    persist();
                    return true;
                }
                return false; 
            }
        }
        return false; 
    }
    public Optional<Booking> findBookingById(int id) {
        return bookings.stream().filter(b -> b.getBookingId() == id).findFirst();
    }
}
class PaymentProcessor {
    private final Random rnd = new Random();

    public boolean process(String cardNumber, String expiry, String cvv, double amount) {
        if (cardNumber.endsWith("0000")) return false;
        if (rnd.nextDouble() < 0.03) return false; // 3% random failure
        try { Thread.sleep(300); } catch (InterruptedException ignored) {}
        return true;
    }
}
public class HotelReservationSystem {
    private static final Scanner sc = new Scanner(System.in);
    private static final DateTimeFormatter fmt = DateTimeFormatter.ISO_LOCAL_DATE;
    private final Hotel hotel = new Hotel();
    private final BookingManager mgr = new BookingManager();
    private final PaymentProcessor payment = new PaymentProcessor();
    public static void main(String[] args) {
        HotelReservationSystem app = new HotelReservationSystem();
        app.seedDemo();
        app.run();
    }
    private void seedDemo() {
    }
    private void run() {
        printHeader();
        boolean running = true;
        while (running) {
            showMenu();
            String choice = sc.nextLine().trim();
            switch (choice) {
                case "1": doSearch(); break;
                case "2": doBook(); break;
                case "3": doCancel(); break;
                case "4": viewBookings(); break;
                case "5": viewBookingDetails(); break;
                case "0": running = false; break;
                default: System.out.println("Unknown option");
            }
        }
        System.out.println("Goodbye!");
    }
    private void printHeader() {
        System.out.println("====================================");
        System.out.println("     Simple Hotel Reservation App   ");
        System.out.println("====================================");
    }
    private void showMenu() {
        System.out.println();
        System.out.println("1) Search available rooms");
        System.out.println("2) Book a room");
        System.out.println("3) Cancel a booking");
        System.out.println("4) List all bookings");
        System.out.println("5) View booking details");
        System.out.println("0) Exit");
        System.out.print("Choose: ");
    }
    private void doSearch() {
        Category cat = readCategory();
        LocalDate[] range = readDateRange();
        if (range == null) return;
        List<Room> available = hotel.searchAvailable(cat, range[0], range[1], mgr.getAllBookings());
        if (available.isEmpty()) {
            System.out.println("No available rooms for that category and date range.");
        } else {
            System.out.println("Available rooms:");
            for (Room r : available) System.out.println(r);
        }
    }
    private void doBook() {
        System.out.println("--- Make a booking ---");
        Category cat = readCategory();
        LocalDate[] range = readDateRange();
        if (range == null) return;
        List<Room> available = hotel.searchAvailable(cat, range[0], range[1], mgr.getAllBookings());
        if (available.isEmpty()) { System.out.println("No rooms available"); return; }
        System.out.println("Choose a room id from the available list:");
        for (Room r : available) System.out.println(r);
        int roomId = readInt("Room id: ");
        Optional<Room> roomOpt = hotel.findRoomById(roomId);
        if (!roomOpt.isPresent()) { System.out.println("Invalid room id"); return; }
        Room room = roomOpt.get();
        long nights = java.time.temporal.ChronoUnit.DAYS.between(range[0], range[1]);
        if (nights <= 0) { System.out.println("Check-out must be after check-in"); return; }
        double amount = nights * room.getPricePerNight();
        System.out.println("Total amount for " + nights + " nights: " + String.format(Locale.US, "%.2f", amount));
        System.out.print("Guest name: "); String guest = sc.nextLine().trim();
        System.out.println("Enter payment details (simulation)");
        System.out.print("Card number (16 digits): "); String card = sc.nextLine().trim();
        System.out.print("Expiry (MM/YY): "); String expiry = sc.nextLine().trim();
        System.out.print("CVV: "); String cvv = sc.nextLine().trim();

        boolean paid = payment.process(card, expiry, cvv, amount);
        if (!paid) {
            System.out.println("Payment failed. Booking not confirmed.");
            mgr.addPaymentFailedBooking(roomId, guest, range[0], range[1], amount);
            return;
        }
        Booking b = mgr.createBooking(roomId, guest, range[0], range[1], amount);
        System.out.println("Booking confirmed! Booking id: " + b.getBookingId());
        System.out.println(b);
    }
    private void doCancel() {
        int id = readInt("Enter booking id to cancel: ");
        Optional<Booking> ob = mgr.findBookingById(id);
        if (!ob.isPresent()) { System.out.println("No such booking"); return; }
        Booking b = ob.get();
        if (b.getStatus() != BookingStatus.CONFIRMED) {
            System.out.println("Booking is not in a cancellable state (status=" + b.getStatus() + ")");
            return;
        }
        System.out.print("Are you sure you want to cancel booking " + id + "? (y/n): ");
        String a = sc.nextLine().trim().toLowerCase();
        if (!a.equals("y")) { System.out.println("Cancelled action"); return; }
        boolean ok = mgr.cancelBooking(id);
        if (ok) System.out.println("Booking cancelled"); else System.out.println("Could not cancel booking");
    }
    private void viewBookings() {
        List<Booking> all = mgr.getAllBookings();
        if (all.isEmpty()) { System.out.println("No bookings yet."); return; }
        for (Booking b : all) System.out.println(b);
    }
    private void viewBookingDetails() {
        int id = readInt("Enter booking id: ");
        Optional<Booking> ob = mgr.findBookingById(id);
        if (!ob.isPresent()) { System.out.println("No such booking"); return; }
        Booking b = ob.get();
        System.out.println("Booking details:\n" + b);
    }
    private Category readCategory() {
        System.out.println("Select category: 1) STANDARD 2) DELUXE 3) SUITE");
        while (true) {
            System.out.print("Choice: ");
            String c = sc.nextLine().trim();
            switch (c) {
                case "1": return Category.STANDARD;
                case "2": return Category.DELUXE;
                case "3": return Category.SUITE;
                default: System.out.println("Invalid choice");
            }
        }
    }
    private LocalDate[] readDateRange() {
        try {
            System.out.print("Check-in date (YYYY-MM-DD): ");
            LocalDate in = LocalDate.parse(sc.nextLine().trim(), fmt);
            System.out.print("Check-out date (YYYY-MM-DD): ");
            LocalDate out = LocalDate.parse(sc.nextLine().trim(), fmt);
            if (!out.isAfter(in)) {
                System.out.println("Check-out must be after check-in");
                return null;
            }
            return new LocalDate[]{in, out};
        } catch (DateTimeParseException e) {
            System.out.println("Invalid date format. Please use YYYY-MM-DD");
            return null;
        }
    }
    private int readInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = sc.nextLine().trim();
            try { return Integer.parseInt(s); } catch (NumberFormatException e) { System.out.println("Enter a number"); }
        }
    }
}
