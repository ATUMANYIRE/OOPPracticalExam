package library.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Encapsulates member identity and the list of ISBNs currently borrowed.
 * The borrowed-books list is exposed only through controlled mutators so
 * the max-borrow limit can be enforced in one place.
 */
public class Member {

    public static final int MAX_BORROW_LIMIT = 5;

    private final int    id;
    private       String name;

    /** ISBNs of books currently on loan to this member. */
    private final List<String> borrowedIsbns = new ArrayList<>();

    public Member(int id, String name) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Member name must not be blank");
        this.id   = id;
        this.name = name;
    }

    // ── Getters ──────────────────────────────────────────────────────────────

    public int    getId()   { return id; }
    public String getName() { return name; }

    /** Returns an unmodifiable view – callers may not modify the list directly. */
    public List<String> getBorrowedIsbns() {
        return Collections.unmodifiableList(borrowedIsbns);
    }

    public int getBorrowedCount() { return borrowedIsbns.size(); }

    // ── Setters ───────────────────────────────────────────────────────────────

    public void setName(String name) { this.name = name; }

    // ── Borrow / return helpers (called by LibraryService under a lock) ───────

    /**
     * Adds an ISBN to the borrowed list.
     *
     * @throws IllegalStateException  if the member is already at the limit
     * @throws IllegalArgumentException if the ISBN is already borrowed
     */
    public void addBorrowedIsbn(String isbn) {
        if (borrowedIsbns.size() >= MAX_BORROW_LIMIT) {
            throw new IllegalStateException(
                    "Member " + id + " has reached the borrow limit of " + MAX_BORROW_LIMIT);
        }
        if (borrowedIsbns.contains(isbn)) {
            throw new IllegalArgumentException(
                    "Member " + id + " is already borrowing " + isbn);
        }
        borrowedIsbns.add(isbn);
    }

    /**
     * Removes an ISBN from the borrowed list.
     *
     * @throws IllegalArgumentException if the member does not currently hold that book
     */
    public void removeBorrowedIsbn(String isbn) {
        if (!borrowedIsbns.remove(isbn)) {
            throw new IllegalArgumentException(
                    "[Return] Rejected: member " + id + " does not currently hold " + isbn);
        }
    }

    public boolean isAtLimit()          { return borrowedIsbns.size() >= MAX_BORROW_LIMIT; }
    public boolean isBorrowing(String isbn) { return borrowedIsbns.contains(isbn); }

    // ── Object overrides ─────────────────────────────────────────────────────

    @Override
    public String toString() {
        return String.format("Member{id=%d, name='%s', borrowed=%s}", id, name, borrowedIsbns);
    }
}
