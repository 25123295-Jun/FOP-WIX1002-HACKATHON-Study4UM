package umstudyspot;

import java.io.File;
import java.io.PrintWriter;
import java.util.Scanner;

/**
 * Represents a student review and rating (1-5 stars) for a StudySpace.
 * Uses a fixed-size plain array paired with an int counter for storage.
 */
public class Review {

    public static Review[] reviews = new Review[200];
    public static int reviewCount = 0;
    private static final String FILE_NAME = "reviews.txt";

    public static final int MIN_RATING = 1;
    public static final int MAX_RATING = 5;

    private String reviewId;
    private String spaceId;
    private String studentName;
    private int rating;
    private String comment;

    /**
     * @throws IllegalArgumentException if rating is not between 1 and 5
     */
    public Review(String reviewId, String spaceId, String studentName, int rating, String comment) {
        validateRating(rating);
        this.reviewId = clean(reviewId);
        this.spaceId = clean(spaceId);
        this.studentName = clean(studentName);
        this.rating = rating;
        this.comment = clean(comment);
    }

    private static void validateRating(int rating) {
        if (rating < MIN_RATING || rating > MAX_RATING) {
            throw new IllegalArgumentException("Rating must be between " + MIN_RATING + " and " + MAX_RATING + ".");
        }
    }

    /**
     * Makes text safe for the pipe-delimited, one-line-per-record file.
     * Null becomes an empty string.
     */
    private static String clean(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("|", "/").replace("\r", " ").replace("\n", " ").trim();
    }

    // Getters and setters
    public String getReviewId() { return reviewId; }
    public String getSpaceId() { return spaceId; }
    public String getStudentName() { return studentName; }
    public int getRating() { return rating; }

    public void setRating(int rating) {
        validateRating(rating);
        this.rating = rating;
    }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = clean(comment); }

    public void displayReview() {
        System.out.printf("[%s] Space: %s | Rating: %d/5 | By: %s%n",
                reviewId, spaceId, rating, studentName);
        System.out.println("   Comment: " + comment);
    }

    public String toFileString() {
        return reviewId + "|" + spaceId + "|" + studentName + "|" + rating + "|" + comment;
    }

    // Static array management methods (matches StudySpace.java style)
    public static boolean addReview(Review review) {
        if (reviewCount >= reviews.length) {
            return false;
        }
        reviews[reviewCount] = review;
        reviewCount++;
        return true;
    }

    /**
     * Returns the next free review ID (e.g. R07), based on the highest existing number,
     * so IDs never collide even if reviews are removed later.
     */
    public static String nextReviewId() {
        int max = 0;
        for (int i = 0; i < reviewCount; i++) {
            String id = reviews[i].getReviewId();
            if (id.length() > 1 && Character.toUpperCase(id.charAt(0)) == 'R') {
                try {
                    max = Math.max(max, Integer.parseInt(id.substring(1)));
                } catch (NumberFormatException e) {
                    // ignore IDs that are not in the R## format
                }
            }
        }
        return String.format("R%02d", max + 1);
    }

    /**
     * Returns true if this student has already reviewed the given space.
     */
    public static boolean hasReviewed(String spaceId, String studentName) {
        for (int i = 0; i < reviewCount; i++) {
            Review r = reviews[i];
            if (r != null
                    && r.getSpaceId().equalsIgnoreCase(spaceId)
                    && r.getStudentName().equalsIgnoreCase(studentName)) {
                return true;
            }
        }
        return false;
    }

    public static int getReviewCountForSpace(String spaceId) {
        int count = 0;
        for (int i = 0; i < reviewCount; i++) {
            if (reviews[i] != null && reviews[i].getSpaceId().equalsIgnoreCase(spaceId)) {
                count++;
            }
        }
        return count;
    }

    public static double getAverageRating(String spaceId) {
        int sum = 0;
        int count = 0;
        for (int i = 0; i < reviewCount; i++) {
            if (reviews[i] != null && reviews[i].getSpaceId().equalsIgnoreCase(spaceId)) {
                sum += reviews[i].getRating();
                count++;
            }
        }
        return (count == 0) ? 0.0 : (double) sum / count;
    }

    /**
     * Loads reviews from reviews.txt using pipe '|' delimiter.
     * A bad line is skipped (with a warning) instead of stopping the whole load.
     */
    public static void loadReviews() {
        File file = new File(FILE_NAME);
        if (!file.exists()) {
            return;
        }
        reviewCount = 0;
        int lineNo = 0;
        try (Scanner sc = new Scanner(file)) {
            while (sc.hasNextLine()) {
                String line = sc.nextLine();
                lineNo++;
                line = line.trim();
                if (line.isEmpty()) continue;

                try {
                    String[] parts = line.split("\\|", -1);
                    if (parts.length < 5) {
                        System.out.println("[Warning] " + FILE_NAME + " line " + lineNo + " skipped: too few fields.");
                        continue;
                    }

                    String rId = parts[0].trim();
                    String sId = parts[1].trim();
                    String student = parts[2].trim();
                    int rating = Integer.parseInt(parts[3].trim());
                    String comment = parts[4].trim();

                    if (!addReview(new Review(rId, sId, student, rating, comment))) {
                        System.out.println("[Warning] Review storage is full; remaining reviews were not loaded.");
                        break;
                    }
                } catch (IllegalArgumentException e) {
                    System.out.println("[Warning] " + FILE_NAME + " line " + lineNo + " skipped: invalid rating.");
                }
            }
        } catch (Exception e) {
            System.out.println("[Warning] Error loading " + FILE_NAME + ": " + e.getMessage());
        }
    }

    /**
     * Saves all reviews to reviews.txt.
     */
    public static void saveReviews() {
        try (PrintWriter pw = new PrintWriter(FILE_NAME)) {
            for (int i = 0; i < reviewCount; i++) {
                pw.println(reviews[i].toFileString());
            }
        } catch (Exception e) {
            System.out.println("[Error] Could not save " + FILE_NAME + ": " + e.getMessage());
        }
    }
}
