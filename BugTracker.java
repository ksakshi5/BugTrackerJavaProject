import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * BugTracker.java
 * Single-file text-based offline bug tracker (Jira-like) using only core Java.
 *
 * Compile: javac BugTracker.java
 * Run:     java BugTracker
 *
 * Data file created: bugs.dat (binary serialization) in the working directory.
 *
 * Author: ChatGPT (example project for resume)
 */
public class BugTracker {

    // --- Simple Bug data model ---
    static class Bug implements Serializable {
        private static final long serialVersionUID = 1L;

        enum Status { OPEN, IN_PROGRESS, RESOLVED, CLOSED }
        enum Priority { LOW, MEDIUM, HIGH, CRITICAL }

        private final int id;
        private String title;
        private String description;
        private final String reporter;
        private String assignee;
        private Status status;
        private Priority priority;
        private final LocalDateTime createdAt;
        private LocalDateTime updatedAt;
        private final List<String> comments = new ArrayList<>();

        Bug(int id, String title, String description, String reporter, Priority priority) {
            this.id = id;
            this.title = title;
            this.description = description;
            this.reporter = reporter;
            this.priority = priority;
            this.status = Status.OPEN;
            this.createdAt = LocalDateTime.now();
            this.updatedAt = createdAt;
        }

        void addComment(String c, String author) {
            comments.add(timestamp() + " " + author + ": " + c);
            touch();
        }

        void touch() {
            updatedAt = LocalDateTime.now();
        }

        String timestamp() {
            return "[" + updatedAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) + "]";
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            sb.append("Bug#").append(id).append(" | ").append(title).append("\n");
            sb.append("  Status : ").append(status).append(" | Priority: ").append(priority).append("\n");
            sb.append("  Reporter: ").append(reporter).append(" | Assignee: ").append((assignee==null? "Unassigned":assignee)).append("\n");
            sb.append("  Created : ").append(createdAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append("\n");
            sb.append("  Updated : ").append(updatedAt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append("\n");
            sb.append("  Description: ").append(description).append("\n");
            if (!comments.isEmpty()) {
                sb.append("  Comments:\n");
                for (String c : comments) sb.append("    - ").append(c).append("\n");
            }
            return sb.toString();
        }
    }

    // --- Manager for bugs with persistence ---
    static class BugManager {
        private final Map<Integer, Bug> bugs = new LinkedHashMap<>();
        private int nextId = 1;
        private final File storageFile;

        BugManager(String storagePath) {
            storageFile = new File(storagePath);
            load();
        }

        synchronized Bug create(String title, String desc, String reporter, Bug.Priority prio) {
            int id = nextId++;
            Bug b = new Bug(id, title, desc, reporter, prio);
            bugs.put(id, b);
            save();
            return b;
        }

        synchronized boolean assign(int id, String assignee) {
            Bug b = bugs.get(id);
            if (b == null) return false;
            b.assignee = assignee;
            b.touch();
            save();
            return true;
        }

        synchronized boolean changeStatus(int id, Bug.Status newStatus) {
            Bug b = bugs.get(id);
            if (b == null) return false;
            b.status = newStatus;
            b.touch();
            save();
            return true;
        }

        synchronized boolean addComment(int id, String comment, String author) {
            Bug b = bugs.get(id);
            if (b == null) return false;
            b.addComment(comment, author);
            save();
            return true;
        }

        synchronized boolean delete(int id) {
            if (bugs.remove(id) != null) {
                save();
                return true;
            }
            return false;
        }

        synchronized List<Bug> listAll() {
            return new ArrayList<>(bugs.values());
        }

        synchronized Bug get(int id) {
            return bugs.get(id);
        }

        synchronized List<Bug> searchByStatus(Bug.Status s) {
            List<Bug> res = new ArrayList<>();
            for (Bug b : bugs.values()) if (b.status == s) res.add(b);
            return res;
        }

        synchronized List<Bug> searchByAssignee(String asg) {
            List<Bug> res = new ArrayList<>();
            for (Bug b : bugs.values()) if (asg.equalsIgnoreCase(b.assignee)) res.add(b);
            return res;
        }

        synchronized List<Bug> searchByPriority(Bug.Priority p) {
            List<Bug> res = new ArrayList<>();
            for (Bug b : bugs.values()) if (b.priority == p) res.add(b);
            return res;
        }

        // persistence: binary serialization
        private synchronized void save() {
            try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(storageFile))) {
                oos.writeInt(nextId);
                oos.writeObject(bugs);
            } catch (IOException e) {
                System.err.println("Failed to save bugs: " + e.getMessage());
            }
        }

        @SuppressWarnings("unchecked")
        private synchronized void load() {
            if (!storageFile.exists()) return;
            try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(storageFile))) {
                nextId = ois.readInt();
                Object obj = ois.readObject();
                if (obj instanceof Map) {
                    Map<Integer, Bug> saved = (Map<Integer, Bug>) obj;
                    bugs.putAll(saved);
                }
            } catch (Exception e) {
                System.err.println("Failed to load bugs (starting fresh): " + e.getMessage());
            }
        }

        synchronized boolean exportReport(String path) {
            try (PrintWriter pw = new PrintWriter(new FileWriter(path))) {
                pw.println("=== Bug Tracker Report ===");
                for (Bug b : bugs.values()) {
                    pw.println(b.toString());
                    pw.println("----------------------------");
                }
                return true;
            } catch (IOException e) {
                return false;
            }
        }
    }

    // --- CLI / UI ---
    private static final Scanner scanner = new Scanner(System.in);
    private static final String STORAGE = "bugs.dat";
    private static BugManager manager;

    public static void main(String[] args) {
        manager = new BugManager(STORAGE);
        System.out.println("=== Offline Text-Based Bug Tracker ===");
        boolean running = true;
        while (running) {
            printMenu();
            String choice = prompt("Select option");
            switch (choice.trim()) {
                case "1": cmdCreate(); break;
                case "2": cmdList(); break;
                case "3": cmdView(); break;
                case "4": cmdAssign(); break;
                case "5": cmdChangeStatus(); break;
                case "6": cmdComment(); break;
                case "7": cmdSearch(); break;
                case "8": cmdDelete(); break;
                case "9": cmdExport(); break;
                case "0": running = false; break;
                default: System.out.println("Unknown option. Try again."); break;
            }
        }
        System.out.println("Exiting. Goodbye!");
    }

    private static void printMenu() {
        System.out.println("\nMenu:");
        System.out.println(" 1. Create bug");
        System.out.println(" 2. List all bugs");
        System.out.println(" 3. View bug by ID");
        System.out.println(" 4. Assign bug");
        System.out.println(" 5. Change status");
        System.out.println(" 6. Add comment");
        System.out.println(" 7. Search (status/assignee/priority)");
        System.out.println(" 8. Delete bug");
        System.out.println(" 9. Export report (text file)");
        System.out.println(" 0. Exit");
    }

    private static void cmdCreate() {
        System.out.println("\n--- Create Bug ---");
        String title = prompt("Title");
        String desc = prompt("Description");
        String reporter = prompt("Reporter name");
        Bug.Priority prio = readPriority();
        Bug b = manager.create(title, desc, reporter, prio);
        System.out.println("Created " + b);
    }

    private static void cmdList() {
        System.out.println("\n--- All Bugs ---");
        List<Bug> all = manager.listAll();
        if (all.isEmpty()) System.out.println("No bugs found.");
        else for (Bug b : all) System.out.println(b);
    }

    private static void cmdView() {
        System.out.println("\n--- View Bug ---");
        int id = readInt("Bug ID");
        Bug b = manager.get(id);
        if (b == null) System.out.println("Bug not found.");
        else System.out.println(b);
    }

    private static void cmdAssign() {
        System.out.println("\n--- Assign Bug ---");
        int id = readInt("Bug ID");
        String asg = prompt("Assignee name");
        boolean ok = manager.assign(id, asg);
        System.out.println(ok ? "Assigned." : "Bug not found.");
    }

    private static void cmdChangeStatus() {
        System.out.println("\n--- Change Status ---");
        int id = readInt("Bug ID");
        Bug.Status s = readStatus();
        boolean ok = manager.changeStatus(id, s);
        System.out.println(ok ? "Status updated." : "Bug not found.");
    }

    private static void cmdComment() {
        System.out.println("\n--- Add Comment ---");
        int id = readInt("Bug ID");
        String author = prompt("Your name");
        String c = prompt("Comment");
        boolean ok = manager.addComment(id, c, author);
        System.out.println(ok ? "Comment added." : "Bug not found.");
    }

    private static void cmdSearch() {
        System.out.println("\n--- Search ---");
        System.out.println(" a) By Status   b) By Assignee   c) By Priority");
        String ch = prompt("Choice (a/b/c)");
        if ("a".equalsIgnoreCase(ch)) {
            Bug.Status s = readStatus();
            List<Bug> res = manager.searchByStatus(s);
            if (res.isEmpty()) System.out.println("No bugs with status " + s);
            else for (Bug b : res) System.out.println(b);
        } else if ("b".equalsIgnoreCase(ch)) {
            String asg = prompt("Assignee name");
            List<Bug> res = manager.searchByAssignee(asg);
            if (res.isEmpty()) System.out.println("No bugs assigned to " + asg);
            else for (Bug b : res) System.out.println(b);
        } else if ("c".equalsIgnoreCase(ch)) {
            Bug.Priority p = readPriority();
            List<Bug> res = manager.searchByPriority(p);
            if (res.isEmpty()) System.out.println("No bugs with priority " + p);
            else for (Bug b : res) System.out.println(b);
        } else System.out.println("Invalid choice.");
    }

    private static void cmdDelete() {
        System.out.println("\n--- Delete Bug ---");
        int id = readInt("Bug ID");
        boolean ok = manager.delete(id);
        System.out.println(ok ? "Deleted." : "Bug not found.");
    }

    private static void cmdExport() {
        System.out.println("\n--- Export Report ---");
        String path = prompt("Enter output path (example: report.txt)");
        boolean ok = manager.exportReport(path);
        System.out.println(ok ? "Exported to " + path : "Export failed.");
    }

    // --- helpers for input ---
    private static String prompt(String label) {
        System.out.print(label + ": ");
        return scanner.nextLine().trim();
    }

    private static int readInt(String label) {
        while (true) {
            String s = prompt(label);
            try { return Integer.parseInt(s); }
            catch (NumberFormatException e) { System.out.println("Enter a valid number."); }
        }
    }

    private static Bug.Priority readPriority() {
        while (true) {
            System.out.println("Priority (LOW, MEDIUM, HIGH, CRITICAL):");
            String s = prompt("Priority").toUpperCase();
            try { return Bug.Priority.valueOf(s); }
            catch (IllegalArgumentException e) { System.out.println("Invalid priority. Try again."); }
        }
    }

    private static Bug.Status readStatus() {
        while (true) {
            System.out.println("Status (OPEN, IN_PROGRESS, RESOLVED, CLOSED):");
            String s = prompt("Status").toUpperCase();
            try { return Bug.Status.valueOf(s); }
            catch (IllegalArgumentException e) { System.out.println("Invalid status. Try again."); }
        }
    }
}
