package umstudyspot;

import java.io.PrintWriter;
import java.util.Scanner;

/**
 * Handles student review menus, input validation, and summary report generation (report.txt).
 */
public class ReviewReportManager {

    public static void showReviewMenu(Scanner sc, String studentName) {
        boolean running = true;
        while (running) {
            System.out.println("\n=== REVIEWS & RATINGS MENU ===");
            System.out.println("1. View Reviews for a Study Space");
            System.out.println("2. Submit a New Review");
            System.out.println("3. View All Reviews");
            System.out.println("0. Back");
            System.out.print("Enter choice: ");

            String input = sc.nextLine().trim();
            if (input.equals("1")) {
                System.out.print("Enter Space ID (e.g., S01): ");
                String spaceId = sc.nextLine().trim().toUpperCase();
                viewReviewsForSpace(spaceId);
            } else if (input.equals("2")) {
                try {
                    submitReview(sc, studentName);
                } catch (InvalidInputException e) {
                    System.out.println("[Invalid Input] " + e.getMessage());
                }
            } else if (input.equals("3")) {
                viewAllReviews();
            } else if (input.equals("0")) {
                running = false;
            } else {
                System.out.println("Invalid option. Please enter 0-3.");
            }
        }
    }

    public static void submitReview(Scanner sc, String studentName) throws InvalidInputException {
        if (Review.reviewCount >= Review.reviews.length) {
            throw new InvalidInputException("Review storage is full.");
        }

        System.out.print("Enter Space ID to review (e.g., S01): ");
        String spaceId = sc.nextLine().trim().toUpperCase();

        if (StudySpace.findById(spaceId) == null) {
            throw new InvalidInputException("Study Space ID '" + spaceId + "' does not exist.");
        }

        if (Review.hasReviewed(spaceId, studentName)) {
            throw new InvalidInputException("You have already reviewed " + spaceId + ".");
        }

        System.out.print("Enter Rating (1 to 5): ");
        int rating;
        try {
            rating = Integer.parseInt(sc.nextLine().trim());
        } catch (NumberFormatException e) {
            throw new InvalidInputException("Rating must be a whole number from 1 to 5.");
        }

        if (rating < Review.MIN_RATING || rating > Review.MAX_RATING) {
            throw new InvalidInputException("Rating must be between 1 and 5.");
        }

        System.out.print("Enter your comment: ");
        String comment = sc.nextLine().trim();
        if (comment.isEmpty()) {
            throw new InvalidInputException("Comment cannot be empty.");
        }

        String reviewId = Review.nextReviewId();
        Review.addReview(new Review(reviewId, spaceId, studentName, rating, comment));
        Review.saveReviews();
        System.out.println("Review " + reviewId + " saved successfully!");
    }

    public static void viewReviewsForSpace(String spaceId) {
        System.out.println("\n--- Reviews for " + spaceId + " ---");
        int count = 0;
        for (int i = 0; i < Review.reviewCount; i++) {
            Review r = Review.reviews[i];
            if (r != null && r.getSpaceId().equalsIgnoreCase(spaceId)) {
                r.displayReview();
                count++;
            }
        }
        if (count == 0) {
            System.out.println("No reviews yet for this space.");
        } else {
            System.out.printf("Average Rating: %.2f / 5.00 (%d reviews)%n",
                    Review.getAverageRating(spaceId), count);
        }
    }

    public static void viewAllReviews() {
        if (Review.reviewCount == 0) {
            System.out.println("No reviews available.");
            return;
        }
        System.out.println("\n--- All Student Reviews (" + Review.reviewCount + ") ---");
        for (int i = 0; i < Review.reviewCount; i++) {
            Review.reviews[i].displayReview();
        }
    }

    public static void generateReport() {
        try (PrintWriter pw = new PrintWriter("report.txt")) {
            System.out.println("\n=== STUDY4UM SUMMARY REPORT ===");
            pw.println("=== STUDY4UM SUMMARY REPORT ===");

            System.out.println("Total Study Spaces : " + StudySpace.spaceCount);
            pw.println("Total Study Spaces : " + StudySpace.spaceCount);

            System.out.println("Total Reviews      : " + Review.reviewCount);
            pw.println("Total Reviews      : " + Review.reviewCount);
            pw.println("--------------------------------------------------------");

            for (int i = 0; i < StudySpace.spaceCount; i++) {
                StudySpace s = StudySpace.spaces[i];
                if (s != null) {
                    double avg = Review.getAverageRating(s.getSpaceId());
                    String ratingStr = (avg > 0) ? String.format("%.2f/5", avg) : "No rating";
                    String line = String.format("[%s] %s (%s) | Seats: %d/%d | Rating: %s",
                            s.getSpaceId(), s.getName(), s.getSpaceType(),
                            s.getOccupiedSeats(), s.getMaxCapacity(), ratingStr);
                    System.out.println(line);
                    pw.println(line);
                }
            }
            System.out.println("Report exported to report.txt!");
        } catch (Exception e) {
            System.out.println("[Error] Could not write report.txt: " + e.getMessage());
        }
    }
}
