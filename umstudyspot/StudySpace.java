package umstudyspot;

import java.io.File;
import java.io.PrintWriter;
import java.util.Scanner;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Abstract base class representing a study space on the Universiti Malaya campus.
 * Stores all study spaces in a fixed-size plain array paired with an int counter.
 */
public abstract class StudySpace {

    public static StudySpace[] spaces = new StudySpace[100];
    public static int spaceCount = 0;
    public static String[] checkInHistory = new String[200];
    public static int historyCount = 0;
    private static final String FILE_NAME = "spaces.txt";
    private static final String HISTORY_FILE = "history.txt";

    protected String spaceId;
    protected String name;
    protected String location;
    protected int maxCapacity;
    protected int occupiedSeats;
    protected boolean hasWifi;
    protected boolean hasSockets;
    protected boolean hasAircon;

    public StudySpace(String spaceId, String name, String location, int maxCapacity,
                      int occupiedSeats, boolean hasWifi, boolean hasSockets, boolean hasAircon) {
        this.spaceId = spaceId;
        this.name = name;
        this.location = location;
        this.maxCapacity = maxCapacity;
        this.occupiedSeats = occupiedSeats;
        this.hasWifi = hasWifi;
        this.hasSockets = hasSockets;
        this.hasAircon = hasAircon;
    }

    // Abstract methods to be implemented by subclasses
    public abstract String getSpaceType();

    public abstract String getRules();

    public abstract double calculateSuitabilityScore();

    public abstract String toFileString();

    // Getters and setters
    public String getSpaceId() {
        return spaceId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public int getMaxCapacity() {
        return maxCapacity;
    }

    public void setMaxCapacity(int maxCapacity) {
        this.maxCapacity = maxCapacity;
        if (this.occupiedSeats > this.maxCapacity) {
            this.occupiedSeats = this.maxCapacity;
        }
    }

    public int getOccupiedSeats() {
        return occupiedSeats;
    }

    public void setOccupiedSeats(int occupiedSeats) {
        if (occupiedSeats < 0) {
            this.occupiedSeats = 0;
        } else if (occupiedSeats > maxCapacity) {
            this.occupiedSeats = maxCapacity;
        } else {
            this.occupiedSeats = occupiedSeats;
        }
    }

    public boolean isHasWifi() {
        return hasWifi;
    }

    public void setHasWifi(boolean hasWifi) {
        this.hasWifi = hasWifi;
    }

    public boolean isHasSockets() {
        return hasSockets;
    }

    public void setHasSockets(boolean hasSockets) {
        this.hasSockets = hasSockets;
    }

    public boolean isHasAircon() {
        return hasAircon;
    }

    public void setHasAircon(boolean hasAircon) {
        this.hasAircon = hasAircon;
    }

    public int getAvailableSeats() {
        return Math.max(0, maxCapacity - occupiedSeats);
    }

    public double getOccupancyPercentage() {
        if (maxCapacity == 0) {
            return 100.0;
        }
        return (occupiedSeats * 100.0) / maxCapacity;
    }

    /**
     * Increments occupiedSeats by 1 if capacity allows.
     */
    public void checkIn() throws InvalidInputException {
        if (occupiedSeats >= maxCapacity) {
            throw new InvalidInputException("Check-in failed: '" + name + "' is currently at full capacity (" + maxCapacity + "/" + maxCapacity + ").");
        }
        occupiedSeats++;
    }

    /**
     * Decrements occupiedSeats by 1 if at least 1 seat is occupied.
     */
    public void checkOut() throws InvalidInputException {
        if (occupiedSeats <= 0) {
            throw new InvalidInputException("Check-out failed: '" + name + "' currently has 0 occupied seats.");
        }
        occupiedSeats--;
    }

    /**
     * Displays formatted details for this study space.
     */
    public void displayDetails() {
        double avgRating = Review.getAverageRating(spaceId);
        String ratingStr = (avgRating > 0) ? String.format("%.1f/5.0 (%d reviews)", avgRating, Review.getReviewCountForSpace(spaceId)) : "No reviews yet";
        System.out.printf("[%s] %s (%s)%n", spaceId, name, getSpaceType());
        System.out.printf("   Location : %s | Seats: %d/%d available (%.0f%% full)%n",
                location, getAvailableSeats(), maxCapacity, getOccupancyPercentage());
        System.out.printf("   Facilities: WiFi[%s] | Sockets[%s] | Aircon[%s]%n",
                hasWifi ? "Yes" : "No", hasSockets ? "Yes" : "No", hasAircon ? "Yes" : "No");
        System.out.printf("   Rating   : %s | Suitability Score: %.1f/100%n",
                ratingStr, calculateSuitabilityScore());
        System.out.printf("   Rules    : %s%n", getRules());
    }

    // Static array management methods
    public static boolean addSpace(StudySpace space) {
        if (spaceCount >= spaces.length) {
            return false;
        }
        spaces[spaceCount] = space;
        spaceCount++;
        return true;
    }

    public static StudySpace findById(String spaceId) {
        for (int i = 0; i < spaceCount; i++) {
            if (spaces[i].getSpaceId().equalsIgnoreCase(spaceId)) {
                return spaces[i];
            }
        }
        return null;
    }

    /**
     * Deletes a space by ID and shifts remaining elements left.
     */
    public static boolean deleteSpaceById(String spaceId) {
        int foundIndex = -1;
        for (int i = 0; i < spaceCount; i++) {
            if (spaces[i].getSpaceId().equalsIgnoreCase(spaceId)) {
                foundIndex = i;
                break;
            }
        }
        if (foundIndex == -1) {
            return false;
        }
        for (int i = foundIndex; i < spaceCount - 1; i++) {
            spaces[i] = spaces[i + 1];
        }
        spaces[spaceCount - 1] = null;
        spaceCount--;
        return true;
    }

    /**
     * Loads study spaces from spaces.txt using pipe '|' delimiter.
     */
    public static void loadSpaces() {
        File file = new File(FILE_NAME);
        if (!file.exists()) {
            return;
        }
        spaceCount = 0;
        try (Scanner sc = new Scanner(file)) {
            while (sc.hasNextLine()) {
                String line = sc.nextLine();
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                String[] parts = line.split("\\|", -1);
                if (parts.length < 10) {
                    continue;
                }
                String type = parts[0].trim().toUpperCase();
                String id = parts[1].trim();
                String name = parts[2].trim();
                String location = parts[3].trim();
                int maxCap = Integer.parseInt(parts[4].trim());
                int occSeats = Integer.parseInt(parts[5].trim());
                boolean wifi = Boolean.parseBoolean(parts[6].trim());
                boolean sockets = Boolean.parseBoolean(parts[7].trim());
                boolean aircon = Boolean.parseBoolean(parts[8].trim());
                String extra = parts[9].trim();

                if (type.equals("LIBRARY")) {
                    boolean is24Hours = Boolean.parseBoolean(extra);
                    addSpace(new LibraryZone(id, name, location, maxCap, occSeats, wifi, sockets, aircon, is24Hours));
                } else if (type.equals("DISCUSSION")) {
                    boolean hasProj = Boolean.parseBoolean(extra);
                    addSpace(new DiscussionRoom(id, name, location, maxCap, occSeats, wifi, sockets, aircon, hasProj));
                } else if (type.equals("CAFE")) {
                    String opHours = extra;
                    String priceRange = "Standard";
                    int openParen = extra.indexOf(" (");
                    if (openParen != -1 && extra.endsWith(")")) {
                        opHours = extra.substring(0, openParen).trim();
                        priceRange = extra.substring(openParen + 2, extra.length() - 1).trim();
                    }
                    addSpace(new CafeStudySpot(id, name, location, maxCap, occSeats, wifi, sockets, aircon, opHours, priceRange));
                }
            }
        } catch (Exception e) {
            System.out.println("[Warning] Error loading " + FILE_NAME + ": " + e.getMessage());
        }
    }

    /**
     * Saves all study spaces to spaces.txt.
     */
    public static void saveSpaces() {
        try (PrintWriter pw = new PrintWriter(FILE_NAME)) {
            for (int i = 0; i < spaceCount; i++) {
                pw.println(spaces[i].toFileString());
            }
        } catch (Exception e) {
            System.out.println("[Error] Could not save " + FILE_NAME + ": " + e.getMessage());
        }
    }

    /**
     * Records a check-in or check-out event into the fixed-size history array and history.txt.
     */
    public static void recordHistory(String spaceId, String spaceName, String location, String action) {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        String entry = ts + "|" + spaceId + "|" + spaceName + "|" + location + "|" + action;
        if (historyCount < checkInHistory.length) {
            checkInHistory[historyCount] = entry;
            historyCount++;
        } else {
            for (int i = 0; i < checkInHistory.length - 1; i++) {
                checkInHistory[i] = checkInHistory[i + 1];
            }
            checkInHistory[checkInHistory.length - 1] = entry;
        }
        saveHistory();
    }

    public static void loadHistory() {
        File file = new File(HISTORY_FILE);
        if (!file.exists()) {
            return;
        }
        historyCount = 0;
        try (Scanner sc = new Scanner(file)) {
            while (sc.hasNextLine()) {
                String line = sc.nextLine();
                line = line.trim();
                if (!line.isEmpty() && historyCount < checkInHistory.length) {
                    checkInHistory[historyCount] = line;
                    historyCount++;
                }
            }
        } catch (Exception e) {
            System.out.println("[Warning] Error loading " + HISTORY_FILE + ": " + e.getMessage());
        }
    }

    public static void saveHistory() {
        try (PrintWriter pw = new PrintWriter(HISTORY_FILE)) {
            for (int i = 0; i < historyCount; i++) {
                pw.println(checkInHistory[i]);
            }
        } catch (Exception e) {
            System.out.println("[Error] Could not save " + HISTORY_FILE + ": " + e.getMessage());
        }
    }
}
