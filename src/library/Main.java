package library;

import library.db.DatabaseManager;
import library.model.Book;
import library.model.Member;
import library.service.LibraryService;
import library.task.BorrowTask;
import library.task.ReturnTask;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Entry point – initialises the schema, seeds data, then runs two
 * concurrent simulations (borrowing and returns) before printing a
 * final report from the database.
 */
public class Main {

    public static void main(String[] args) throws InterruptedException {

        // ── 1. Schema ─────────────────────────────────────────────────────────
        DatabaseManager.initializeSchema();

        // ── 2. Seed catalogue ─────────────────────────────────────────────────
        LibraryService service = new LibraryService();

        service.addBook(new Book("978-0132350884", "Clean Code",              "Robert C. Martin",  2008));
        service.addBook(new Book("978-0134685991", "Effective Java",          "Joshua Bloch",      2017));
        service.addBook(new Book("978-0596009205", "Head First Design Patterns","Eric Freeman",    2004));
        service.addBook(new Book("978-1491950357", "Building Microservices",  "Sam Newman",        2015));
        service.addBook(new Book("978-0201633610", "Design Patterns",         "Erich Gamma et al.",1994));
        service.addBook(new Book("978-0134757599", "Refactoring",             "Martin Fowler",     2018));
        service.addBook(new Book("978-0136083238", "Core Java Vol. I",        "Cay Horstmann",     2018));
        service.addBook(new Book("978-0321356680", "Effective Java (2nd ed.)","Joshua Bloch",      2008));

        service.addMember(new Member(1, "Alice"));
        service.addMember(new Member(2, "Bob"));
        service.addMember(new Member(3, "Carol"));
        service.addMember(new Member(4, "David"));

        // ── 3. Initial catalogue snapshot ─────────────────────────────────────
        printAvailable("\n--- Initial catalog: available books ---", service);

        // ── 4. Concurrent borrowing ───────────────────────────────────────────
        System.out.println("\n=== Simulating concurrent borrowing (multiple librarians) ===\n");
        ExecutorService borrowPool = Executors.newFixedThreadPool(4);

        borrowPool.submit(new BorrowTask("Librarian-A", service, 2, "978-0132350884"));
        borrowPool.submit(new BorrowTask("Librarian-B", service, 3, "978-0132350884")); // race on same book
        borrowPool.submit(new BorrowTask("Librarian-C", service, 1, "978-0134685991"));
        borrowPool.submit(new BorrowTask("Librarian-D", service, 1, "978-0596009205"));
        borrowPool.submit(new BorrowTask("Librarian-A", service, 1, "978-1491950357"));
        borrowPool.submit(new BorrowTask("Librarian-B", service, 1, "978-0201633610"));
        borrowPool.submit(new BorrowTask("Librarian-D", service, 1, "978-0136083238"));
        borrowPool.submit(new BorrowTask("Librarian-C", service, 1, "978-0134757599"));
        borrowPool.submit(new BorrowTask("Librarian-A", service, 4, "978-0321356680"));

        shutdownAndAwait(borrowPool, "borrow pool");

        printAvailable("\n--- Catalog after concurrent borrowing: available books ---", service);

        Member alice = service.getMember(1);
        System.out.printf("Member 1 (Alice) now holds %d book(s): %s%n",
                alice.getBorrowedCount(), alice.getBorrowedIsbns());

        // ── 5. Concurrent returns ─────────────────────────────────────────────
        System.out.println("\n=== Simulating concurrent returns (including two librarians racing on one return) ===\n");
        ExecutorService returnPool = Executors.newFixedThreadPool(4);

        // Two librarians try to return the same book for member 1 – only one should win
        String firstBorrowed = alice.getBorrowedIsbns().isEmpty()
                ? "978-1491950357"
                : alice.getBorrowedIsbns().get(0);

        returnPool.submit(new ReturnTask("Librarian-A", service, 1, firstBorrowed));
        returnPool.submit(new ReturnTask("Librarian-B", service, 1, firstBorrowed)); // duplicate return attempt
        returnPool.submit(new ReturnTask("Librarian-C", service, 2, "978-0132350884"));

        shutdownAndAwait(returnPool, "return pool");

        printAvailable("\n--- Catalog after returns: available books ---", service);

        // ── 6. Final DB report ────────────────────────────────────────────────
        service.printAllBorrowingRecords();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static void printAvailable(String header, LibraryService service) {
        System.out.println(header);
        List<Book> available = service.getAvailableBooks();
        if (available.isEmpty()) {
            System.out.println("  (no books currently available)");
        } else {
            available.stream()
                     .sorted((a, b) -> a.getTitle().compareToIgnoreCase(b.getTitle()))
                     .forEach(b -> System.out.println("  " + b));
        }
    }

    private static void shutdownAndAwait(ExecutorService pool, String name)
            throws InterruptedException {
        pool.shutdown();
        if (!pool.awaitTermination(30, TimeUnit.SECONDS)) {
            System.err.println("[Main] Timeout waiting for " + name);
            pool.shutdownNow();
        }
    }
}
