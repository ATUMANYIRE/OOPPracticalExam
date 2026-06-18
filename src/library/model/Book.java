package library.model;

/**
 * Encapsulates all book data.
 * isbn is the natural primary key (immutable after creation).
 */
public class Book {

    private final String isbn;
    private String title;
    private String author;
    private int publicationYear;
    private boolean available;

    public Book(String isbn, String title, String author, int publicationYear) {
        if (isbn == null || isbn.isBlank())  throw new IllegalArgumentException("ISBN must not be blank");
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Title must not be blank");
        if (author == null || author.isBlank()) throw new IllegalArgumentException("Author must not be blank");
        this.isbn            = isbn;
        this.title           = title;
        this.author          = author;
        this.publicationYear = publicationYear;
        this.available       = true;          // new books start as available
    }

    // ── Getters ──────────────────────────────────────────────────────────────

    public String  getIsbn()            { return isbn; }
    public String  getTitle()           { return title; }
    public String  getAuthor()          { return author; }
    public int     getPublicationYear() { return publicationYear; }
    public boolean isAvailable()        { return available; }

    // ── Setters (only mutable fields) ────────────────────────────────────────

    public void setTitle(String title)                   { this.title = title; }
    public void setAuthor(String author)                 { this.author = author; }
    public void setPublicationYear(int publicationYear)  { this.publicationYear = publicationYear; }
    public void setAvailable(boolean available)          { this.available = available; }

    // ── Object overrides ─────────────────────────────────────────────────────

    @Override
    public String toString() {
        return String.format("Book{isbn='%s', title='%s', author='%s', year=%d, available=%b}",
                isbn, title, author, publicationYear, available);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Book)) return false;
        return isbn.equals(((Book) o).isbn);
    }

    @Override
    public int hashCode() { return isbn.hashCode(); }
}
