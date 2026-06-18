package library.service;

import library.db.DatabaseManager;
import library.model.Book;
import library.model.BorrowingRecord;
import library.model.Member;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Central service / DAO for all library operations.
 *
 * Thread-safety strategy
 * ──────────────────────
 * • The in-memory catalog (books map) and member state are protected by a
 *   per-ISBN ReentrantLock.  This means two librarians can borrow *different*
 *   books in parallel while still preventing a race on the *same* book.
 * • The member's borrowed-list is also mutated only while the book lock is held,
 *   so member state stays consistent with book availability.
 */
public class LibraryService {

    // ── In-memory state ───────────────────────────────────────────────────────

    /** isbn → Book (loaded at startup, kept in sync with DB) */
    private final Map<String, Book>   books   = new ConcurrentHashMap<>();
    /** memberId → Member */
    private final Map<Integer, Member> members = new ConcurrentHashMap<>();

    /**
     * Per-ISBN locks.  Created lazily; a lock is never removed once created so
     * that a thread waiting on a lock cannot miss its creation.
     */
    private final ConcurrentHashMap<String, ReentrantLock> bookLocks = new ConcurrentHashMap<>();

    // ── Catalogue management ──────────────────────────────────────────────────

    public void addBook(Book book) {
        books.put(book.getIsbn(), book);
        persistBook(book);
    }

    public void addMember(Member member) {
        members.put(member.getId(), member);
        persistMember(member);
    }

    /** Returns an unmodifiable snapshot of books that are currently available. */
    public List<Book> getAvailableBooks() {
        List<Book> available = new ArrayList<>();
        for (Book b : books.values()) {
            if (b.isAvailable()) available.add(b);
        }
        return Collections.unmodifiableList(available);
    }

    /** Returns every book regardless of availability. */
    public List<Book> getAllBooks() {
        return Collections.unmodifiableList(new ArrayList<>(books.values()));
    }

    // ── Borrow ────────────────────────────────────────────────────────────────

    /**
     * Attempts to lend {@code isbn} to {@code memberId}.
     *
     * @return true on success, false if the request was rejected for any
     *         business reason (unavailable, limit reached, unknown entity …)
     */
    public boolean borrowBook(int memberId, String isbn) {
        Member member = members.get(memberId);
        Book   book   = books.get(isbn);

        if (member == null) {
            System.out.println("[Borrow] Unknown member: " + memberId);
            return false;
        }
        if (book == null) {
            System.out.println("[Borrow] Unknown ISBN: " + isbn);
            return false;
        }

        // Acquire the per-book lock – prevents two threads lending the same book
        ReentrantLock lock = bookLocks.computeIfAbsent(isbn, k -> new ReentrantLock());
        lock.lock();
        try {
            // ── Business-rule checks (inside the lock) ────────────────────────
            if (!book.isAvailable()) {
                System.out.printf("[Borrow] Rejected: '%s' is not available%n", isbn);
                return false;
            }
            if (member.isAtLimit()) {
                System.out.printf("[Borrow] Rejected: member %d has reached the borrow limit%n", memberId);
                return false;
            }
            if (member.isBorrowing(isbn)) {
                System.out.printf("[Borrow] Rejected: member %d is already borrowing %s%n", memberId, isbn);
                return false;
            }

            // ── Persist BEFORE updating in-memory state ───────────────────────
            if (!recordBorrow(memberId, isbn)) {
                return false;   // DB error already logged
            }

            // ── Commit in-memory state ────────────────────────────────────────
            book.setAvailable(false);
            member.addBorrowedIsbn(isbn);
            return true;

        } finally {
            lock.unlock();
        }
    }

    // ── Return ────────────────────────────────────────────────────────────────

    /**
     * Processes the return of {@code isbn} by {@code memberId}.
     *
     * @return true on success, false on any rejection
     */
    public boolean returnBook(int memberId, String isbn) {
        Member member = members.get(memberId);
        Book   book   = books.get(isbn);

        if (member == null) {
            System.out.println("[Return] Unknown member: " + memberId);
            return false;
        }
        if (book == null) {
            System.out.println("[Return] Unknown ISBN: " + isbn);
            return false;
        }

        ReentrantLock lock = bookLocks.computeIfAbsent(isbn, k -> new ReentrantLock());
        lock.lock();
        try {
            if (!member.isBorrowing(isbn)) {
                System.out.printf("[Return] Rejected: member %d does not currently hold %s%n",
                        memberId, isbn);
                return false;
            }

            // ── Persist BEFORE updating in-memory state ───────────────────────
            if (!recordReturn(memberId, isbn)) {
                return false;
            }

            // ── Commit in-memory state ────────────────────────────────────────
            member.removeBorrowedIsbn(isbn);
            book.setAvailable(true);
            return true;

        } finally {
            lock.unlock();
        }
    }

    // ── JDBC – borrow transaction ─────────────────────────────────────────────

    /**
     * Inserts a borrowing_records row and marks the book unavailable in one
     * database transaction.  Rolls back on any error.
     */
    private boolean recordBorrow(int memberId, String isbn) {
        String insertRecord  = "INSERT INTO borrowing_records (member_id, isbn, borrow_date) VALUES (?, ?, ?)";
        String markUnavail   = "UPDATE books SET available = FALSE WHERE isbn = ?";

        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement psInsert = conn.prepareStatement(insertRecord);
                     PreparedStatement psUpdate = conn.prepareStatement(markUnavail)) {

                    psInsert.setInt(1, memberId);
                    psInsert.setString(2, isbn);
                    psInsert.setDate(3, Date.valueOf(LocalDate.now()));
                    psInsert.executeUpdate();

                    psUpdate.setString(1, isbn);
                    psUpdate.executeUpdate();
                }
                conn.commit();
                return true;

            } catch (SQLException e) {
                conn.rollback();
                System.err.printf("[LibraryService] DB error during borrow of %s: %s%n",
                        isbn, e.getMessage());
                return false;
            }
        } catch (SQLException e) {
            System.err.printf("[LibraryService] Connection error during borrow of %s: %s%n",
                    isbn, e.getMessage());
            return false;
        }
    }

    // ── JDBC – return transaction ─────────────────────────────────────────────

    /**
     * Sets the return_date on the most recent open record for this member/book
     * and marks the book available again – all in one database transaction.
     */
    private boolean recordReturn(int memberId, String isbn) {
        String updateRecord = """
                UPDATE borrowing_records
                SET    return_date = ?
                WHERE  member_id   = ?
                  AND  isbn        = ?
                  AND  return_date IS NULL
                  AND  record_id   = (
                       SELECT MAX(record_id)
                       FROM   borrowing_records
                       WHERE  member_id   = ?
                         AND  isbn        = ?
                         AND  return_date IS NULL
                  )""";
        String markAvail = "UPDATE books SET available = TRUE WHERE isbn = ?";

        try (Connection conn = DatabaseManager.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement psRecord = conn.prepareStatement(updateRecord);
                     PreparedStatement psAvail  = conn.prepareStatement(markAvail)) {

                    psRecord.setDate  (1, Date.valueOf(LocalDate.now()));
                    psRecord.setInt   (2, memberId);
                    psRecord.setString(3, isbn);
                    psRecord.setInt   (4, memberId);
                    psRecord.setString(5, isbn);
                    psRecord.executeUpdate();

                    psAvail.setString(1, isbn);
                    psAvail.executeUpdate();
                }
                conn.commit();
                return true;

            } catch (SQLException e) {
                conn.rollback();
                System.err.printf("[LibraryService] DB error during return of %s: %s%n",
                        isbn, e.getMessage());
                return false;
            }
        } catch (SQLException e) {
            System.err.printf("[LibraryService] Connection error during return of %s: %s%n",
                    isbn, e.getMessage());
            return false;
        }
    }

    // ── JDBC – initial persistence (books & members) ──────────────────────────

    private void persistBook(Book book) {
        String sql = """
                INSERT INTO books (isbn, title, author, publication_year, available)
                VALUES (?, ?, ?, ?, ?)
                ON CONFLICT (isbn) DO UPDATE
                  SET title            = EXCLUDED.title,
                      author           = EXCLUDED.author,
                      publication_year = EXCLUDED.publication_year,
                      available        = EXCLUDED.available""";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString (1, book.getIsbn());
            ps.setString (2, book.getTitle());
            ps.setString (3, book.getAuthor());
            ps.setInt    (4, book.getPublicationYear());
            ps.setBoolean(5, book.isAvailable());
            ps.executeUpdate();

        } catch (SQLException e) {
            System.err.printf("[LibraryService] Failed to persist book %s: %s%n",
                    book.getIsbn(), e.getMessage());
        }
    }

    private void persistMember(Member member) {
        String sql = """
                INSERT INTO members (member_id, name)
                VALUES (?, ?)
                ON CONFLICT (member_id) DO UPDATE SET name = EXCLUDED.name""";

        try (Connection conn = DatabaseManager.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt   (1, member.getId());
            ps.setString(2, member.getName());
            ps.executeUpdate();

        } catch (SQLException e) {
            System.err.printf("[LibraryService] Failed to persist member %d: %s%n",
                    member.getId(), e.getMessage());
        }
    }

    // ── JDBC – reporting ──────────────────────────────────────────────────────

    /** Reads and prints all borrowing_records rows from the database. */
    public void printAllBorrowingRecords() {
        String sql = """
                SELECT br.record_id, m.name, br.isbn, b.title,
                       br.borrow_date, br.return_date
                FROM   borrowing_records br
                JOIN   members m ON m.member_id = br.member_id
                JOIN   books   b ON b.isbn       = br.isbn
                ORDER  BY br.record_id""";

        try (Connection conn = DatabaseManager.getConnection();
             Statement  stmt = conn.createStatement();
             ResultSet  rs   = stmt.executeQuery(sql)) {

            System.out.println("\n=== Persisted borrowing_records (read back via JDBC) ===\n");
            boolean any = false;
            while (rs.next()) {
                any = true;
                System.out.printf("  Record #%d | %-15s | %-13s | %-35s | borrowed: %s | returned: %s%n",
                        rs.getInt   ("record_id"),
                        rs.getString("name"),
                        rs.getString("isbn"),
                        rs.getString("title"),
                        rs.getDate  ("borrow_date"),
                        rs.getDate  ("return_date") != null ? rs.getDate("return_date") : "—");
            }
            if (!any) System.out.println("  (no records found)");

        } catch (SQLException e) {
            System.err.println("[LibraryService] Failed to read borrowing records: " + e.getMessage());
        }
    }

    // ── Member helper ─────────────────────────────────────────────────────────

    public Member getMember(int memberId) { return members.get(memberId); }
}
