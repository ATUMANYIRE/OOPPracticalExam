package library.task;

import library.service.LibraryService;

/**
 * Represents a librarian processing a book-return request.
 * Mirrors BorrowTask – used by the concurrent-return simulation.
 */
public class ReturnTask implements Runnable {

    private final String         librarianName;
    private final LibraryService service;
    private final int            memberId;
    private final String         isbn;

    public ReturnTask(String librarianName, LibraryService service,
                      int memberId, String isbn) {
        this.librarianName = librarianName;
        this.service       = service;
        this.memberId      = memberId;
        this.isbn          = isbn;
    }

    @Override
    public void run() {
        String threadName = Thread.currentThread().getName();
        System.out.printf("%s (%s) is processing: member %d wants to return %s%n",
                librarianName, threadName, memberId, isbn);

        boolean success = service.returnBook(memberId, isbn);

        System.out.printf("%s -> return of %s for member %d %s%n",
                librarianName, isbn, memberId, success ? "SUCCEEDED" : "FAILED");
    }
}
