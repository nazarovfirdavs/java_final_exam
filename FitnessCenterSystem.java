import java.io.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

public class FitnessCenterSystem {

    enum Plan {
        BASIC(30), STANDARD(50), PREMIUM(80);
        final double monthlyPrice;
        Plan(double price) { monthlyPrice = price; }

        double priceFor(int months) {
            double discount = months >= 12 ? 0.20 : months >= 6 ? 0.10 : 0;
            return monthlyPrice * months * (1 - discount);
        }
    }

    static abstract class Person implements Serializable {
        final int id;
        String name, phone;

        Person(int id, String name, String phone) {
            this.id = id;
            this.name = name;
            this.phone = phone;
        }

        abstract String role();

        @Override
        public String toString() {
            return String.format("%s #%d | %-18s | %-14s", role(), id, name, phone);
        }
    }

    static class Member extends Person {
        Plan plan;
        LocalDate expiry;
        LocalDate frozenSince; 
        Integer trainerId;
        final List<LocalDate> visits = new ArrayList<>();

        Member(int id, String name, String phone, Plan plan, int months) {
            super(id, name, phone);
            this.plan = plan;
            this.expiry = LocalDate.now().plusMonths(months);
        }

        boolean isActive() { return frozenSince == null && !expiry.isBefore(LocalDate.now()); }

        String status() { return frozenSince != null ? "FROZEN" : isActive() ? "ACTIVE" : "EXPIRED"; }

        @Override String role() { return "Member"; }

        @Override
        public String toString() {
            return super.toString() + String.format(" | %-8s | until %s | %s", plan, expiry, status());
        }
    }

    static class Trainer extends Person {
        String specialty;

        Trainer(int id, String name, String phone, String specialty) {
            super(id, name, phone);
            this.specialty = specialty;
        }

        @Override String role() { return "Trainer"; }

        @Override
        public String toString() { return super.toString() + " | " + specialty; }
    }

    static class GymClass implements Serializable {
        final int id, trainerId, capacity;
        final String title, schedule;
        final Set<Integer> booked = new LinkedHashSet<>();
        final LinkedList<Integer> waitlist = new LinkedList<>();

        GymClass(int id, String title, String schedule, int trainerId, int capacity) {
            this.id = id;
            this.title = title;
            this.schedule = schedule;
            this.trainerId = trainerId;
            this.capacity = capacity;
        }
    }

    static class Payment implements Serializable {
        final int memberId;
        final double amount;
        final String note;
        final LocalDate date = LocalDate.now();

        Payment(int memberId, double amount, String note) {
            this.memberId = memberId;
            this.amount = amount;
            this.note = note;
        }
    }

    static class Equipment implements Serializable {
        final int id;
        final String name;
        boolean working = true;
        LocalDate lastService = LocalDate.now();

        Equipment(int id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    static class Database implements Serializable {
        final Map<Integer, Member> members = new LinkedHashMap<>();
        final Map<Integer, Trainer> trainers = new LinkedHashMap<>();
        final Map<Integer, GymClass> classes = new LinkedHashMap<>();
        final Map<Integer, Equipment> equipment = new LinkedHashMap<>();
        final List<Payment> payments = new ArrayList<>();
        String password = "admin123";
        int lastId = 100;

        int nextId() { return ++lastId; }
    }

    static class GymException extends RuntimeException {
        GymException(String message) { super(message); }
    }

 
    static final Scanner in = new Scanner(System.in);
    static final File FILE = new File("gym.dat");
    static Database db;

    static String text(String prompt) {
        while (true) {
            System.out.print(prompt + ": ");
            String s = in.nextLine().trim();
            if (!s.isEmpty()) return s;
            System.out.println("This field cannot be empty.");
        }
    }

    static int number(String prompt, int min, int max) {
        while (true) {
            try {
                int n = Integer.parseInt(text(prompt));
                if (n >= min && n <= max) return n;
            } catch (NumberFormatException ignored) { }
            System.out.println("Enter a whole number from " + min + " to " + max);
        }
    }

    static int askId(String what) { return number(what + " ID", 1, Integer.MAX_VALUE); }

    static <T> T find(Map<Integer, T> map, String what) {
        T item = map.get(askId(what));
        if (item == null) throw new GymException(what + " not found.");
        return item;
    }

    static Plan askPlan() {
        for (Plan p : Plan.values())
            System.out.printf("%d. %s ($%.0f/month)%n", p.ordinal() + 1, p, p.monthlyPrice);
        return Plan.values()[number("Plan", 1, Plan.values().length) - 1];
    }

    static Database load() {
        if (!FILE.exists()) return new Database();
        try (ObjectInputStream s = new ObjectInputStream(new FileInputStream(FILE))) {
            return (Database) s.readObject();
        } catch (IOException | ClassNotFoundException e) {
            throw new IllegalStateException("Cannot read gym.dat. Move or delete it and restart.", e);
        }
    }

    static void save() {
        try (ObjectOutputStream s = new ObjectOutputStream(new FileOutputStream(FILE))) {
            s.writeObject(db);
        } catch (IOException e) {
            System.out.println("Save failed: " + e.getMessage());
        }
    }

    static int menu(String title, String... options) {
        System.out.println("\n===== " + title + " =====");
        for (int i = 0; i < options.length; i++) System.out.println((i + 1) + ". " + options[i]);
        System.out.println("0. Back / Exit");
        return number("Choose", 0, options.length);
    }

    static <T> void show(Collection<T> items) {
        if (items.isEmpty()) System.out.println("Nothing to show.");
        items.forEach(System.out::println);
    }

    static void members() {
        int c;
        while ((c = menu("MEMBERS", "Register", "List all", "Search by name/phone", "Renew membership",
                "Freeze / Unfreeze", "Check-in", "Assign trainer", "Profile", "Update phone", "Delete")) != 0) {
            switch (c) {
                case 1 -> register();
                case 2 -> show(db.members.values().stream()
                        .sorted(Comparator.comparing((Member m) -> m.name.toLowerCase()))
                        .collect(Collectors.toList()));
                case 3 -> {
                    String q = text("Search").toLowerCase();
                    show(db.members.values().stream()
                            .filter(m -> m.name.toLowerCase().contains(q) || m.phone.contains(q))
                            .collect(Collectors.toList()));
                }
                case 4 -> renew(find(db.members, "Member"));
                case 5 -> toggleFreeze(find(db.members, "Member"));
                case 6 -> checkIn(find(db.members, "Member"));
                case 7 -> {
                    Member m = find(db.members, "Member");
                    show(db.trainers.values());
                    m.trainerId = find(db.trainers, "Trainer").id;
                    System.out.println("Trainer assigned.");
                }
                case 8 -> profile(find(db.members, "Member"));
                case 9 -> find(db.members, "Member").phone = text("New phone");
                case 10 -> delete(find(db.members, "Member"));
            }
            save();
        }
    }

    static void register() {
        String name = text("Full name");
        String phone = text("Phone");
        if (db.members.values().stream().anyMatch(m -> m.phone.equals(phone)))
            throw new GymException("This phone is already registered.");
        Plan plan = askPlan();
        int months = number("Months (6+ gives 10% off, 12+ gives 20% off)", 1, 36);
        Member m = new Member(db.nextId(), name, phone, plan, months);
        db.members.put(m.id, m);
        pay(m, plan.priceFor(months), "Registration: " + plan);
        System.out.println("Registered! Member ID = " + m.id);
    }

    static void pay(Member m, double amount, String note) {
        db.payments.add(new Payment(m.id, amount, note));
        System.out.printf("Payment received: $%.2f%n", amount);
    }

    static void renew(Member m) {
        if (m.frozenSince != null) throw new GymException("Unfreeze the membership first.");
        Plan plan = askPlan();
        int months = number("Months", 1, 36);
        if (m.isActive() && plan != m.plan)
            throw new GymException("The plan can be changed only after the current one expires.");
        LocalDate start = m.isActive() ? m.expiry : LocalDate.now();
        m.plan = plan;
        m.expiry = start.plusMonths(months);
        pay(m, plan.priceFor(months), "Renewal: " + plan);
    }

    static void toggleFreeze(Member m) {
        if (m.frozenSince != null) {
            long days = ChronoUnit.DAYS.between(m.frozenSince, LocalDate.now());
            m.expiry = m.expiry.plusDays(days);
            m.frozenSince = null;
            System.out.println("Unfrozen. New expiry date: " + m.expiry);
        } else {
            if (!m.isActive()) throw new GymException("Only active memberships can be frozen.");
            m.frozenSince = LocalDate.now();
            System.out.println("Membership frozen.");
        }
    }

    static void checkIn(Member m) {
        if (!m.isActive()) throw new GymException("Access denied: membership is " + m.status());
        if (m.visits.contains(LocalDate.now())) throw new GymException("Already checked in today.");
        m.visits.add(LocalDate.now());
        System.out.println("Welcome, " + m.name + "!");
    }

    static void profile(Member m) {
        System.out.println(m);
        Trainer t = m.trainerId == null ? null : db.trainers.get(m.trainerId);
        System.out.println("Trainer: " + (t == null ? "none" : t.name));
        System.out.println("Total visits: " + m.visits.size());
        db.classes.values().stream().filter(g -> g.booked.contains(m.id))
                .forEach(g -> System.out.println("Booked: " + g.title + " (" + g.schedule + ")"));
        db.payments.stream().filter(p -> p.memberId == m.id)
                .forEach(p -> System.out.printf("%s  $%.2f  %s%n", p.date, p.amount, p.note));
    }

    static void delete(Member m) {
        if (!text("Delete " + m.name + "? (yes/no)").equalsIgnoreCase("yes")) return;
        db.classes.values().forEach(g -> cancel(g, m.id));
        db.members.remove(m.id);
        System.out.println("Deleted.");
    }


    static void trainers() {
        int c;
        while ((c = menu("TRAINERS", "Add", "List", "View clients", "Remove")) != 0) {
            switch (c) {
                case 1 -> {
                    Trainer t = new Trainer(db.nextId(), text("Name"), text("Phone"), text("Specialty"));
                    db.trainers.put(t.id, t);
                    System.out.println("Added. Trainer ID = " + t.id);
                }
                case 2 -> show(db.trainers.values());
                case 3 -> {
                    int id = find(db.trainers, "Trainer").id;
                    show(db.members.values().stream()
                            .filter(m -> Objects.equals(m.trainerId, id))
                            .collect(Collectors.toList()));
                }
                case 4 -> {
                    int id = find(db.trainers, "Trainer").id;
                    if (db.classes.values().stream().anyMatch(g -> g.trainerId == id))
                        throw new GymException("This trainer still has classes. Delete them first.");
                    db.members.values().stream().filter(m -> Objects.equals(m.trainerId, id))
                            .forEach(m -> m.trainerId = null);
                    db.trainers.remove(id);
                    System.out.println("Removed.");
                }
            }
            save();
        }
    }


    static void classes() {
        int c;
        while ((c = menu("CLASSES", "Create", "Schedule", "Book", "Cancel booking", "Delete")) != 0) {
            switch (c) {
                case 1 -> {
                    show(db.trainers.values());
                    int trainerId = find(db.trainers, "Trainer").id;
                    GymClass g = new GymClass(db.nextId(), text("Title"), text("Schedule (e.g. Mon 18:00)"),
                            trainerId, number("Capacity", 1, 100));
                    db.classes.put(g.id, g);
                    System.out.println("Class ID = " + g.id);
                }
                case 2 -> listClasses();
                case 3 -> {
                    listClasses();
                    book(find(db.classes, "Class"), find(db.members, "Member"));
                }
                case 4 -> cancel(find(db.classes, "Class"), askId("Member"));
                case 5 -> db.classes.remove(find(db.classes, "Class").id);
            }
            save();
        }
    }

    static void listClasses() {
        if (db.classes.isEmpty()) System.out.println("No classes yet.");
        for (GymClass g : db.classes.values())
            System.out.printf("#%d | %-15s | %-12s | %s | %d/%d booked | waiting: %d%n",
                    g.id, g.title, g.schedule, db.trainers.get(g.trainerId).name,
                    g.booked.size(), g.capacity, g.waitlist.size());
    }

    static void book(GymClass g, Member m) {
        if (!m.isActive()) throw new GymException("Membership is not active.");
        if (m.plan == Plan.BASIC) throw new GymException("BASIC plan does not include group classes.");
        if (g.booked.contains(m.id) || g.waitlist.contains(m.id))
            throw new GymException("Already booked or waiting.");
        if (g.booked.size() < g.capacity) {
            g.booked.add(m.id);
            System.out.println("Booked.");
        } else {
            g.waitlist.add(m.id);
            System.out.println("Class is full. Added to the waitlist.");
        }
    }

    static void cancel(GymClass g, int memberId) {
        g.waitlist.remove(Integer.valueOf(memberId));
        if (g.booked.remove(memberId) && !g.waitlist.isEmpty()) {
            int next = g.waitlist.removeFirst();
            g.booked.add(next);
            System.out.println("Member " + next + " moved from the waitlist into " + g.title);
        }
    }


    static void equipment() {
        int c;
        while ((c = menu("EQUIPMENT", "Add", "List", "Report broken", "Mark as serviced")) != 0) {
            switch (c) {
                case 1 -> {
                    Equipment e = new Equipment(db.nextId(), text("Equipment name"));
                    db.equipment.put(e.id, e);
                    System.out.println("Equipment ID = " + e.id);
                }
                case 2 -> db.equipment.values().forEach(e -> System.out.printf("#%d | %-20s | %s | serviced %s%n",
                        e.id, e.name, e.working ? "OK" : "BROKEN", e.lastService));
                case 3 -> find(db.equipment, "Equipment").working = false;
                case 4 -> {
                    Equipment e = find(db.equipment, "Equipment");
                    e.working = true;
                    e.lastService = LocalDate.now();
                }
            }
            save();
        }
    }

    static void reports() {
        int c;
        while ((c = menu("REPORTS", "Dashboard", "Expiring in 7 days", "Top 5 visitors",
                "Revenue between dates", "Export members to CSV")) != 0) {
            switch (c) {
                case 1 -> dashboard();
                case 2 -> {
                    LocalDate limit = LocalDate.now().plusDays(7);
                    show(db.members.values().stream()
                            .filter(m -> m.isActive() && !m.expiry.isAfter(limit))
                            .collect(Collectors.toList()));
                }
                case 3 -> db.members.values().stream()
                        .sorted(Comparator.comparingInt((Member m) -> m.visits.size()).reversed())
                        .limit(5)
                        .forEach(m -> System.out.println(m.name + " - " + m.visits.size() + " visits"));
                case 4 -> revenue();
                case 5 -> exportCsv();
            }
        }
    }

    static void dashboard() {
        long active = db.members.values().stream().filter(Member::isActive).count();
        System.out.println("Members: " + db.members.size() + " (active: " + active + ")");
        System.out.println("Trainers: " + db.trainers.size() + " | Classes: " + db.classes.size());
        System.out.println("Broken equipment: " + db.equipment.values().stream().filter(e -> !e.working).count());
        System.out.printf("Total revenue: $%.2f%n", db.payments.stream().mapToDouble(p -> p.amount).sum());
        System.out.println("Members by plan: " + db.members.values().stream()
                .collect(Collectors.groupingBy(m -> m.plan, Collectors.counting())));
    }

    static void revenue() {
        try {
            LocalDate from = LocalDate.parse(text("From (YYYY-MM-DD)"));
            LocalDate to = LocalDate.parse(text("To (YYYY-MM-DD)"));
            double sum = db.payments.stream()
                    .filter(p -> !p.date.isBefore(from) && !p.date.isAfter(to))
                    .mapToDouble(p -> p.amount).sum();
            System.out.printf("Revenue: $%.2f%n", sum);
        } catch (DateTimeParseException e) {
            System.out.println("Wrong date format.");
        }
    }

    static void exportCsv() {
        try (PrintWriter out = new PrintWriter("members.csv", "UTF-8")) {
            out.println("id,name,phone,plan,expiry,status");
            for (Member m : db.members.values())
                out.printf("%d,\"%s\",\"%s\",%s,%s,%s%n", m.id, m.name.replace("\"", "\"\""),
                        m.phone.replace("\"", "\"\""), m.plan, m.expiry, m.status());
            System.out.println("Saved to members.csv");
        } catch (IOException e) {
            System.out.println("Export failed: " + e.getMessage());
        }
    }


    static boolean login() {
        for (int left = 3; left > 0; left--) {
            if (text("Username").equals("admin") & text("Password").equals(db.password)) return true;
            System.out.println("Wrong login. Attempts left: " + (left - 1));
        }
        return false;
    }

    public static void main(String[] args) {
        db = load();
        System.out.println("*** FITNESS CENTER MANAGEMENT SYSTEM ***");
        if (!login()) return;
        while (true) {
            try {
                int c = menu("MAIN MENU", "Members", "Trainers", "Classes", "Equipment",
                        "Reports", "Change password");
                if (c == 0) break;
                switch (c) {
                    case 1 -> members();
                    case 2 -> trainers();
                    case 3 -> classes();
                    case 4 -> equipment();
                    case 5 -> reports();
                    case 6 -> {
                        db.password = text("New password");
                        save();
                    }
                }
            } catch (GymException e) {
                System.out.println("! " + e.getMessage());
            } catch (NoSuchElementException e) {
                break; 
            }
        }
        save();
        System.out.println("Data saved. Goodbye!");
    }
}