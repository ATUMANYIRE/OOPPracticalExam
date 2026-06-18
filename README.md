# Library Management System
### Java OOP · Collections · Multithreading · JDBC · PostgreSQL

---

## Project Structure

```
library-system/
├── src/
│   └── library/
│       ├── Main.java                   ← Entry point / simulation driver
│       ├── db/
│       │   └── DatabaseManager.java   ← JDBC connection + schema creation
│       ├── model/
│       │   ├── Book.java              ← Encapsulated book entity
│       │   ├── Member.java            ← Encapsulated member + borrow limit
│       │   └── BorrowingRecord.java   ← Maps to borrowing_records table
│       ├── service/
│       │   └── LibraryService.java    ← Core DAO + business logic (thread-safe)
│       └── task/
│           ├── BorrowTask.java        ← Runnable for concurrent borrow sim
│           └── ReturnTask.java        ← Runnable for concurrent return sim
├── lib/
│   └── DOWNLOAD_DRIVER.txt           ← Place postgresql-42.7.3.jar here
├── library-system.iml
└── README.md
```

---

## Prerequisites

| Tool | Version |
|------|---------|
| JDK  | 17 or 21 (ms-21 already configured) |
| PostgreSQL | 12 or later |
| IntelliJ IDEA | 2024+ |

---

## Step 1 – Download the PostgreSQL JDBC Driver

1. Go to https://jdbc.postgresql.org/download/
2. Download **postgresql-42.7.3.jar**
3. Place the JAR inside the `lib/` folder of this project

---

## Step 2 – Create the PostgreSQL Database

Open **pgAdmin** or `psql` and run:

```sql
CREATE DATABASE library_db;
```

The Java application will create the three tables automatically on first run.

---

## Step 3 – Open in IntelliJ

1. **File → Open** → select the `library-system` folder
2. IntelliJ will detect `library-system.iml` and import the module
3. If it asks about the SDK, select **ms-21** (or your installed JDK 17/21)
4. The `lib/postgresql-42.7.3.jar` will be auto-detected as a module dependency

---

## Step 4 – (Optional) Override the DB credentials via environment variables

The credentials default to:

| Variable | Default |
|----------|---------|
| `DB_URL` | `jdbc:postgresql://localhost:5432/library_db` |
| `DB_USER` | `postgres` |
| `DB_PASSWORD` | *(set in DatabaseManager.java)* |

To override without editing source code:
**Run → Edit Configurations → Environment variables** and add the variables there.

---

## Step 5 – Run

Press the green **▶ Run** button on `Main` (the run configuration is pre-configured).

---

## What the Simulation Does

1. **Schema init** – creates `books`, `members`, `borrowing_records` if not present
2. **Seeds** 8 books and 4 members into the DB
3. **Concurrent borrow phase** – 4 librarian threads race to borrow books:
   - Two librarians try to borrow the same book simultaneously → only one wins
   - Member 1 borrows up to 5 books → 6th attempt is rejected (limit enforced)
4. **Concurrent return phase** – two librarians race to return the same book → only one wins
5. **DB report** – reads all `borrowing_records` back via JDBC and prints them

---

## Task Coverage Checklist

| Task | Implementation |
|------|---------------|
| Task 1 – DB Schema | `DatabaseManager.initializeSchema()` creates all 3 tables with FKs |
| Task 2 – Encapsulation | `Book`, `Member`, `BorrowingRecord` – all fields private with getters/setters |
| Task 3 – Collections & Limit | `Member` holds `List<String> borrowedIsbns`, limit = 5, enforced in `borrowBook()` |
| Task 4 – Multithreading | `BorrowTask`/`ReturnTask` implement `Runnable`; `ExecutorService` with 4 threads; per-ISBN `ReentrantLock` prevents double-borrow |
| Task 5 – JDBC Persistence | `recordBorrow()` / `recordReturn()` use `PreparedStatement` inside explicit transactions with `rollback()` on error; `try-with-resources` closes all connections |
