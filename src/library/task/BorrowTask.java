package library.task;

import library.service.LibraryService;

/**
 * Represents a single librarian processing a borrow request.
 *
 * Each instance carries one (memberId, isbn) pair.  When run by an
 * ExecutorService thread the task calls LibraryService.borrowBook(),
 * which is the single thread-safe entry point for all borrow operations.
 */
public class BorrowTask implements Runnable {

    private final String         librarianName;
    private final LibraryService service;
    private final int            memberId;
    private final String         isbn;

    public BorrowTask(String librarianName, LibraryService service,
                      int memberId, String isbn) {
        this.librarianName = librarianName;
        this.service       = service;
        this.memberId      = memberId;
        this.isbn          = isbn;
    }

    @Override
    public void run() {
        String threadName = Thread.currentThread().getName();
        System.out.printf("%s (%s) is processing: member %d wants to borrow %s%n",
                librarianName, threadName, memberId, isbn);

        boolean success = service.borrowBook(memberId, isbn);

        System.out.printf("%s -> borrow of %s for member %d %s%n",
                librarianName, isbn, memberId, success ? "SUCCEEDED" : "FAILED");
    }
}
