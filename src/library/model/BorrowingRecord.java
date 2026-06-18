package library.model;

import java.time.LocalDate;

/**
 * Represents a single borrowing transaction (maps to the borrowing_records table).
 */
public class BorrowingRecord {

    private final int       recordId;
    private final int       memberId;
    private final String    isbn;
    private final LocalDate borrowDate;
    private       LocalDate returnDate;   // null until the book is returned

    public BorrowingRecord(int recordId, int memberId, String isbn,
                           LocalDate borrowDate, LocalDate returnDate) {
        this.recordId   = recordId;
        this.memberId   = memberId;
        this.isbn       = isbn;
        this.borrowDate = borrowDate;
        this.returnDate = returnDate;
    }

    public int       getRecordId()   { return recordId; }
    public int       getMemberId()   { return memberId; }
    public String    getIsbn()       { return isbn; }
    public LocalDate getBorrowDate() { return borrowDate; }
    public LocalDate getReturnDate() { return returnDate; }

    public void setReturnDate(LocalDate returnDate) { this.returnDate = returnDate; }

    @Override
    public String toString() {
        return String.format(
                "BorrowingRecord{id=%d, member=%d, isbn='%s', borrowed=%s, returned=%s}",
                recordId, memberId, isbn, borrowDate,
                returnDate != null ? returnDate : "not yet");
    }
}
