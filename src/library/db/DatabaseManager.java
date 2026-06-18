package library.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Manages the PostgreSQL JDBC connection and owns schema initialisation.
 *
 * Connection details are read from environment variables so that passwords
 * never have to be hard-coded in source files:
 *
 *   DB_URL      jdbc:postgresql://localhost:5432/library_db
 *   DB_USER     postgres
 *   DB_PASSWORD <your password>
 *
 * If the environment variables are absent the values below are used as
 * fallback defaults (useful during development).
 */
public class DatabaseManager {

    // ── Connection defaults (override via env vars in production) ─────────────
    private static final String DEFAULT_URL  = "jdbc:postgresql://localhost:5432/library_db";
    private static final String DEFAULT_USER = "postgres";
    private static final String DEFAULT_PASS = "ligwuwfi";

    private static final String URL;
    private static final String USER;
    private static final String PASS;

    static {
        URL  = System.getenv("DB_URL")      != null ? System.getenv("DB_URL")      : DEFAULT_URL;
        USER = System.getenv("DB_USER")     != null ? System.getenv("DB_USER")     : DEFAULT_USER;
        PASS = System.getenv("DB_PASSWORD") != null ? System.getenv("DB_PASSWORD") : DEFAULT_PASS;

        // Ensure the PostgreSQL JDBC driver is registered
        try {
            Class.forName("org.postgresql.Driver");
        } catch (ClassNotFoundException e) {
            throw new ExceptionInInitializerError(
                    "[DatabaseManager] PostgreSQL JDBC driver not found on classpath.\n" +
                    "Add postgresql-<version>.jar to your project libraries.\n" + e.getMessage());
        }
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Opens and returns a new JDBC connection.
     * The caller is responsible for closing the connection (use try-with-resources).
     */
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASS);
    }

    /**
     * Creates all required tables if they do not already exist.
     * Safe to call multiple times (idempotent).
     */
    public static void initializeSchema() {
        String createBooks = """
                CREATE TABLE IF NOT EXISTS books (
                    isbn             VARCHAR(20)  PRIMARY KEY,
                    title            VARCHAR(255) NOT NULL,
                    author           VARCHAR(255) NOT NULL,
                    publication_year INT          NOT NULL,
                    available        BOOLEAN      NOT NULL DEFAULT TRUE
                )""";

        String createMembers = """
                CREATE TABLE IF NOT EXISTS members (
                    member_id INT          PRIMARY KEY,
                    name      VARCHAR(255) NOT NULL
                )""";

        String createBorrowingRecords = """
                CREATE TABLE IF NOT EXISTS borrowing_records (
                    record_id   SERIAL      PRIMARY KEY,
                    member_id   INT         NOT NULL REFERENCES members(member_id),
                    isbn        VARCHAR(20) NOT NULL REFERENCES books(isbn),
                    borrow_date DATE        NOT NULL,
                    return_date DATE
                )""";

        try (Connection conn = getConnection();
             Statement  stmt = conn.createStatement()) {

            stmt.execute(createBooks);
            stmt.execute(createMembers);
            stmt.execute(createBorrowingRecords);
            System.out.println("[DatabaseManager] Schema initialised successfully.");

        } catch (SQLException e) {
            System.err.println("[DatabaseManager] Failed to initialise schema: " + e.getMessage());
        }
    }
}
