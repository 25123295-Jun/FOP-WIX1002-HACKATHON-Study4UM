package umstudyspot;

import java.io.File;
import java.io.PrintWriter;
import java.util.Scanner;

/**
 * Entry point and main router for Study4UM - Smart Study Space Finder.
 * Aligns all 4 team modules: StudySpace, UserManager, ReviewReportManager, AIHelper & WebServer.
 */
public class MainApp {

    public static final Scanner SC = new Scanner(System.in);
    public static UserManager userManager;

    public static void main(String[] args) {
        initializeSampleDataIfMissing();
        StudySpace.loadSpaces();
        StudySpace.loadHistory();
        userManager = new UserManager();
        if (userManager.getUserCount() == 0) {
            File uf = new File("users.txt");
            if (uf.exists()) uf.delete();
            initializeSampleDataIfMissing();
            userManager = new UserManager();
        }
        Review.loadReviews();

        System.out.println("=======================================================");
        System.out.println("    STUDY4UM - SMART STUDY SPACE FINDER (SDG 4)    ");
        System.out.println("   Universiti Malaya | WIX1002 & FOP Hackathon Project ");
        System.out.println("=======================================================");

        int port = 8080;
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.trim().isEmpty()) {
            try {
                port = Integer.parseInt(envPort.trim());
            } catch (NumberFormatException ignored) {
                port = 8080;
            }
        }
        WebServer.start(port);
        if (!java.awt.GraphicsEnvironment.isHeadless()) {
            WebServer.openInBrowser();
        }

        boolean appRunning = true;
        while (appRunning) {
            if (!SC.hasNextLine()) {
                System.out.println("Cloud/headless mode active. Web server staying alive on port " + port + "...");
                while (true) {
                    try {
                        Thread.sleep(60000);
                    } catch (InterruptedException ie) {
                        break;
                    }
                }
                break;
            }
            System.out.println("\n--- MAIN MENU ---");
            System.out.println("1. Login (Console)");
            System.out.println("2. Register New Student Account");
            System.out.println("3. Open Web Map in Browser (" + WebServer.getStatusText() + ")");
            System.out.println("4. Exit");

            try {
                int choice = readIntInRange(SC, "Choose an option (1-4): ", 1, 4);
                switch (choice) {
                    case 1:
                        handleLogin();
                        break;
                    case 2:
                        handleRegistration();
                        break;
                    case 3:
                        WebServer.openInBrowser();
                        break;
                    case 4:
                        WebServer.stop();
                        StudySpace.saveSpaces();
                        userManager.saveUsers();
                        Review.saveReviews();
                        System.out.println("Thank you for using Study4UM. Happy studying!");
                        appRunning = false;
                        break;
                }
            } catch (InvalidInputException e) {
                System.out.println("[Input Error] " + e.getMessage());
            }
        }
        SC.close();
    }

    private static void handleLogin() {
        System.out.println("\n--- USER LOGIN ---");
        try {
            String username = readNonEmptyString(SC, "Matric No / Username: ");
            String password = readNonEmptyString(SC, "Password: ");

            User currentUser = userManager.login(username, password);
            if (currentUser == null) {
                System.out.println("Invalid username or password. Please try again.");
                return;
            }
            if (currentUser instanceof AdminUser) {
                showAdminDashboard((AdminUser) currentUser);
            } else if (currentUser instanceof StudentUser) {
                showStudentDashboard((StudentUser) currentUser);
            }
        } catch (InvalidInputException e) {
            System.out.println("[Login Error] " + e.getMessage());
        }
    }

    private static void handleRegistration() {
        System.out.println("\n--- STUDENT REGISTRATION ---");
        try {
            String userID = readNonEmptyString(SC, "Enter User ID (e.g., U004): ");
            String username = readNonEmptyString(SC, "Enter Matric No / Username (e.g., 23009999): ");
            String name = readNonEmptyString(SC, "Enter Full Name: ");
            String password = readNonEmptyString(SC, "Create Password: ");

            userManager.registerUser("Student", userID, username, password, name);
            System.out.println("Registration successful! You can now log in as " + username + ".");
        } catch (InvalidInputException | UserManagementException e) {
            System.out.println("[Registration Error] " + e.getMessage());
        }
    }

    private static void showStudentDashboard(StudentUser student) {
        boolean running = true;
        while (running) {
            System.out.println("\n=== STUDENT DASHBOARD (" + student.getName() + ") ===");
            System.out.println("1. Browse All Study Spaces");
            System.out.println("2. Check In to a Space");
            System.out.println("3. Check Out from a Space");
            System.out.println("4. Reviews & Ratings Menu");
            System.out.println("5. AI Smart Spot Recommender");
            System.out.println("0. Logout");
            try {
                int ch = readIntInRange(SC, "Choose option (0-5): ", 0, 5);
                if (ch == 1) {
                    for (int i = 0; i < StudySpace.spaceCount; i++) {
                        StudySpace.spaces[i].displayDetails();
                    }
                } else if (ch == 2) {
                    String id = readNonEmptyString(SC, "Enter Space ID to Check In: ").toUpperCase();
                    StudySpace sp = StudySpace.findById(id);
                    if (sp == null) {
                        System.out.println("Space ID not found.");
                    } else if (!student.checkIn(id)) {
                        System.out.println("You are already checked in to " + student.getCheckedInSpaceID() + ".");
                    } else {
                        sp.checkIn();
                        StudySpace.recordHistory(sp.getSpaceId(), sp.getName(), sp.getLocation(), "CHECK-IN");
                        StudySpace.saveSpaces();
                        System.out.println("Checked in to " + sp.getName() + "!");
                    }
                } else if (ch == 3) {
                    String id = readNonEmptyString(SC, "Enter Space ID to Check Out: ").toUpperCase();
                    StudySpace sp = StudySpace.findById(id);
                    if (sp == null) {
                        System.out.println("Space ID not found.");
                    } else if (!student.checkOut(id)) {
                        System.out.println("You are not checked in to " + id + ".");
                    } else {
                        sp.checkOut();
                        StudySpace.recordHistory(sp.getSpaceId(), sp.getName(), sp.getLocation(), "CHECK-OUT");
                        StudySpace.saveSpaces();
                        System.out.println("Checked out from " + sp.getName() + "!");
                    }
                } else if (ch == 4) {
                    ReviewReportManager.showReviewMenu(SC, student.getName());
                } else if (ch == 5) {
                    runAISmartRecommender(student);
                } else if (ch == 0) {
                    running = false;
                }
            } catch (InvalidInputException e) {
                System.out.println("[Input Error] " + e.getMessage());
            }
        }
    }

    private static void showAdminDashboard(AdminUser admin) {
        boolean running = true;
        while (running) {
            System.out.println("\n=== ADMIN DASHBOARD (" + admin.getName() + ") ===");
            System.out.println("1. View All Study Spaces");
            System.out.println("2. Reset All Occupied Seats");
            System.out.println("3. Generate Summary Report (report.txt)");
            System.out.println("4. View Registered Users");
            System.out.println("0. Logout");
            try {
                int ch = readIntInRange(SC, "Choose option (0-4): ", 0, 4);
                if (ch == 1) {
                    for (int i = 0; i < StudySpace.spaceCount; i++) {
                        StudySpace.spaces[i].displayDetails();
                    }
                } else if (ch == 2) {
                    for (int i = 0; i < StudySpace.spaceCount; i++) {
                        StudySpace.spaces[i].setOccupiedSeats(0);
                    }
                    StudySpace.saveSpaces();
                    System.out.println("All study spaces reset to 0 occupied seats.");
                } else if (ch == 3) {
                    ReviewReportManager.generateReport();
                } else if (ch == 4) {
                    userManager.displayUsers();
                } else if (ch == 0) {
                    running = false;
                }
            } catch (InvalidInputException e) {
                System.out.println("[Input Error] " + e.getMessage());
            }
        }
    }

    public static void runAISmartRecommender(StudentUser student) {
        System.out.println("\n--- AI SMART SPOT RECOMMENDER ---");
        try {
            String studyGoal = readNonEmptyString(SC,
                    "Describe what you need (e.g., 'quiet solo revision with sockets'): ");
            boolean needWifi = readBooleanYN(SC, "Must have WiFi? (Y/N): ");
            boolean needSockets = readBooleanYN(SC, "Must have Power Sockets? (Y/N): ");
            boolean needAircon = readBooleanYN(SC, "Must have Air-Conditioning? (Y/N): ");

            System.out.println("\nContacting Study4UM AI...");
            String result = getSmartRecommendation(student.getName(), studyGoal, needWifi, needSockets, needAircon);
            System.out.println("\n" + result);
        } catch (InvalidInputException e) {
            System.out.println("[Input Error] " + e.getMessage());
        }
    }

    /**
     * Shared AI + Offline Rule-Based Smart Spot Recommender used by both Console and WebServer.
     */
    public static String getSmartRecommendation(String studentName, String studyGoal,
                                                boolean needWifi, boolean needSockets, boolean needAircon) {
        if (StudySpace.spaceCount == 0) {
            return "No study spaces available in the system right now.";
        }

        StringBuilder spaceSummary = new StringBuilder();
        for (int i = 0; i < StudySpace.spaceCount; i++) {
            StudySpace sp = StudySpace.spaces[i];
            double avg = Review.getAverageRating(sp.getSpaceId());
            spaceSummary.append(String.format(
                    "- [%s] %s (%s) at %s | Free: %d/%d | WiFi:%s Sockets:%s Aircon:%s | Score:%.1f | Rating:%.1f\n",
                    sp.getSpaceId(), sp.getName(), sp.getSpaceType(), sp.getLocation(),
                    sp.getAvailableSeats(), sp.getMaxCapacity(),
                    sp.isHasWifi() ? "Y" : "N", sp.isHasSockets() ? "Y" : "N", sp.isHasAircon() ? "Y" : "N",
                    sp.calculateSuitabilityScore(), avg));
        }

        String prompt = "You are Study4UM AI for Universiti Malaya students. "
                + "Student: " + studentName + ". Need: \"" + studyGoal + "\". "
                + "Required -> WiFi:" + needWifi + ", Sockets:" + needSockets + ", Aircon:" + needAircon + ". "
                + "Live UM spaces:\n" + spaceSummary
                + "Recommend the top 2 best matching spaces with their IDs, free seats, and short practical reasons.";

        try {
            String aiReply = AIHelper.ask(prompt);
            return "[AI Live Recommendation]\n" + aiReply;
        } catch (AIServiceException e) {
            AIHelper.logAI("ERROR", "Fallback triggered: " + e.getMessage());
            return buildOfflineFallbackRecommendation(studyGoal, needWifi, needSockets, needAircon, e.getMessage());
        }
    }

    private static String buildOfflineFallbackRecommendation(String studyGoal, boolean needWifi,
                                                             boolean needSockets, boolean needAircon, String reason) {
        String goalLower = (studyGoal == null) ? "" : studyGoal.toLowerCase();
        StudySpace best1 = null, best2 = null;
        double s1 = -1, s2 = -1;

        for (int i = 0; i < StudySpace.spaceCount; i++) {
            StudySpace sp = StudySpace.spaces[i];
            if (needWifi && !sp.isHasWifi()) continue;
            if (needSockets && !sp.isHasSockets()) continue;
            if (needAircon && !sp.isHasAircon()) continue;
            if (sp.getAvailableSeats() <= 0) continue;

            double score = sp.calculateSuitabilityScore();
            if (goalLower.contains("quiet") || goalLower.contains("solo") || goalLower.contains("exam")) {
                if (sp instanceof LibraryZone) score += 20.0;
            }
            if (goalLower.contains("group") || goalLower.contains("discuss") || goalLower.contains("project")) {
                if (sp instanceof DiscussionRoom) score += 20.0;
            }
            if (goalLower.contains("coffee") || goalLower.contains("cafe") || goalLower.contains("food")) {
                if (sp instanceof CafeStudySpot) score += 20.0;
            }
            if (goalLower.contains("24") || goalLower.contains("night") || goalLower.contains("late")) {
                if (sp instanceof LibraryZone && ((LibraryZone) sp).is24Hours()) score += 25.0;
            }
            score += Review.getAverageRating(sp.getSpaceId()) * 4.0;

            if (score > s1) {
                s2 = s1; best2 = best1;
                s1 = score; best1 = sp;
            } else if (score > s2) {
                s2 = score; best2 = sp;
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("[Offline Smart Fallback - ").append(reason).append("]\n");
        if (best1 == null) {
            sb.append("No space matches all strict filters with free seats right now. Try relaxing one filter.");
            return sb.toString();
        }
        sb.append("1) [").append(best1.getSpaceId()).append("] ").append(best1.getName())
          .append(" @ ").append(best1.getLocation())
          .append(" | Free: ").append(best1.getAvailableSeats()).append("/").append(best1.getMaxCapacity())
          .append(String.format(" | Match Score: %.1f\n", s1))
          .append("   Rules: ").append(best1.getRules()).append("\n");
        if (best2 != null) {
            sb.append("2) [").append(best2.getSpaceId()).append("] ").append(best2.getName())
              .append(" @ ").append(best2.getLocation())
              .append(" | Free: ").append(best2.getAvailableSeats()).append("/").append(best2.getMaxCapacity())
              .append(String.format(" | Match Score: %.1f\n", s2))
              .append("   Rules: ").append(best2.getRules());
        }
        return sb.toString();
    }

    // --- Input Validation Helpers throwing InvalidInputException ---

    public static int readIntInRange(Scanner sc, String prompt, int min, int max) throws InvalidInputException {
        System.out.print(prompt);
        String line = sc.nextLine().trim();
        int val;
        try {
            val = Integer.parseInt(line);
        } catch (NumberFormatException e) {
            throw new InvalidInputException("Invalid number '" + line + "'. Please enter an integer from " + min + " to " + max + ".");
        }
        if (val < min || val > max) {
            throw new InvalidInputException("Choice must be between " + min + " and " + max + ".");
        }
        return val;
    }

    public static String readNonEmptyString(Scanner sc, String prompt) throws InvalidInputException {
        System.out.print(prompt);
        String line = sc.nextLine().trim();
        if (line.isEmpty()) {
            throw new InvalidInputException("Input cannot be empty.");
        }
        return line;
    }

    public static boolean readBooleanYN(Scanner sc, String prompt) throws InvalidInputException {
        System.out.print(prompt);
        String line = sc.nextLine().trim().toUpperCase();
        if (line.equals("Y") || line.equals("YES")) return true;
        if (line.equals("N") || line.equals("NO")) return false;
        throw new InvalidInputException("Please enter Y or N.");
    }

    private static void initializeSampleDataIfMissing() {
        File spacesFile = new File("spaces.txt");
        if (!spacesFile.exists()) {
            try (PrintWriter pw = new PrintWriter(spacesFile)) {
                pw.println("LIBRARY|SP01|UM Central Library Main Hall|Central Library|500|340|true|true|true|false");
                pw.println("LIBRARY|SP02|Central Library 24-Hour Study Area|Central Library|70|62|true|true|true|true");
                pw.println("LIBRARY|SP03|Za'ba Memorial Library Reading Room|Central Library|120|45|true|true|true|false");
                pw.println("LIBRARY|SP04|Built Environment Library|Mercu Alam Bina|133|50|true|true|true|false");
                pw.println("DISCUSSION|SP05|FSKTM Block B Student Centre|FSKTM|45|28|true|true|true|false");
                pw.println("DISCUSSION|SP06|FSKTM Block A The Cube|FSKTM|30|18|true|true|true|true");
                pw.println("DISCUSSION|SP07|The Cube @ KK12|KK12|40|38|true|false|true|false");
                pw.println("DISCUSSION|SP08|Perdanasiswa Complex Study Lounge|Perdanasiswa|80|35|true|true|false|false");
                pw.println("CAFE|SP09|ZUS Signature @ UM Library|Central Library|35|20|true|true|true|8:00AM-8:00PM (RM8-RM15)");
                pw.println("CAFE|SP10|He & She Coffee @ UM Central|Lingkungan Budi|30|15|true|true|true|8:30AM-9:00PM (Under RM10)");
                pw.println("LIBRARY|SP11|T.J. Danaraj Medical Library|Faculty of Medicine|180|95|true|true|true|false");
                pw.println("LIBRARY|SP12|Tan Sri Prof. Ahmad Ibrahim Law Library|Faculty of Law|160|70|true|true|true|false");
                pw.println("LIBRARY|SP13|UM Central Library Information Common (Level 3)|Central Library|110|65|true|true|true|false");
                pw.println("LIBRARY|SP14|Engineering Library|Faculty of Engineering|140|60|true|true|true|false");
                pw.println("LIBRARY|SP15|Indian Studies Library Reading Room|Faculty of Arts & Social Sciences|60|22|true|true|true|false");
                pw.println("DISCUSSION|SP16|Collaborative Learning Area (CoLA) @ Central Library|Central Library|50|30|true|true|true|true");
                pw.println("DISCUSSION|SP17|UM Central Library Level 2 Discussion Rooms|Central Library|36|20|true|true|true|true");
                pw.println("DISCUSSION|SP18|Law Library Discussion Room|Faculty of Law|24|10|true|true|true|true");
                pw.println("CAFE|SP19|He & She Coffee @ KK12|KK12|40|26|true|true|true|10:30AM-10:30PM (Under RM12)");
                pw.println("CAFE|SP20|Rumah Universiti Cafe|Lingkungan Budi|65|25|true|false|true|8:00AM-5:00PM (RM6-RM12)");
            } catch (Exception e) {
                System.out.println("[Warning] Could not seed spaces.txt: " + e.getMessage());
            }
        }

        File usersFile = new File("users.txt");
        if (!usersFile.exists()) {
            try (PrintWriter pw = new PrintWriter(usersFile)) {
                pw.println("U001|admin|admin123|System Administrator|Admin");
                pw.println("U002|23004512|pass123|Aina Sofea|Student");
                pw.println("U003|23008891|pass123|Daniel Lim|Student");
            } catch (Exception e) {
                System.out.println("[Warning] Could not seed users.txt: " + e.getMessage());
            }
        }

        File reviewsFile = new File("reviews.txt");
        if (!reviewsFile.exists()) {
            try (PrintWriter pw = new PrintWriter(reviewsFile)) {
                pw.println("R01|SP01|Aina Sofea|5|Very quiet and spacious, ideal for exam revision!");
                pw.println("R02|SP02|Daniel Lim|4|Lifesaver during finals week, though sockets fill up fast.");
                pw.println("R03|SP06|Aina Sofea|5|Great whiteboard and projector for our WIX1002 group discussion.");
                pw.println("R04|SP09|Daniel Lim|4|Good coffee and cold aircon right next to Central Library.");
                pw.println("R05|SP11|Aina Sofea|5|Super peaceful medical library with reliable WiFi and sockets.");
                pw.println("R06|SP16|Daniel Lim|5|CoLA is awesome for group coding with plenty of plug points.");
                pw.println("R07|SP19|Aina Sofea|4|Great late-evening study spot right beside KK12!");
            } catch (Exception e) {
                System.out.println("[Warning] Could not seed reviews.txt: " + e.getMessage());
            }
        }

        File configFile = new File("config.txt");
        if (!configFile.exists()) {
            try (PrintWriter pw = new PrintWriter(configFile)) {
                pw.println("API_URL=https://api.ilmu.ai/anthropic/v1/messages");
                pw.println("API_KEY=sk-6b533606ac597e6f6e4f1e01218c05e01be1047537c0ddaf");
                pw.println("MODEL=ilmu-glm-5.3");
            } catch (Exception e) {
                System.out.println("[Warning] Could not seed config.txt: " + e.getMessage());
            }
        }
    }
}
