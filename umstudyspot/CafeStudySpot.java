package umstudyspot;

/**
 * Represents a campus cafe or food spot suitable for casual or group study at Universiti Malaya.
 */
public class CafeStudySpot extends StudySpace {

    private String operatingHours;
    private String priceRange;

    public CafeStudySpot(String spaceId, String name, String location, int maxCapacity,
                         int occupiedSeats, boolean hasWifi, boolean hasSockets,
                         boolean hasAircon, String operatingHours, String priceRange) {
        super(spaceId, name, location, maxCapacity, occupiedSeats, hasWifi, hasSockets, hasAircon);
        this.operatingHours = cleanHours(operatingHours);
        this.priceRange = cleanPrice(priceRange);
    }

    /**
     * Makes operating hours safe for the pipe-delimited file:
     * '|' would shift columns, and '(' ')' would confuse the "hours (price)" format.
     */
    private static String cleanHours(String hours) {
        if (hours == null || hours.trim().isEmpty()) {
            return "Not specified";
        }
        return hours.replace("|", "/").replace("(", "[").replace(")", "]").trim();
    }

    private static String cleanPrice(String price) {
        if (price == null || price.trim().isEmpty()) {
            return "Standard";
        }
        return price.replace("|", "/").replace("(", "[").replace(")", "]").trim();
    }

    public String getOperatingHours() {
        return operatingHours;
    }

    public void setOperatingHours(String operatingHours) {
        this.operatingHours = cleanHours(operatingHours);
    }

    public String getPriceRange() {
        return priceRange;
    }

    public void setPriceRange(String priceRange) {
        this.priceRange = cleanPrice(priceRange);
    }

    @Override
    public String getSpaceType() {
        return "Cafe Study Spot (" + priceRange + ")";
    }

    @Override
    public String getRules() {
        return "Food & drinks allowed; keep noise moderate; Operating Hours: " + operatingHours + ".";
    }

    @Override
    public double calculateSuitabilityScore() {
        double availabilityRatio = (maxCapacity > 0) ? ((double) getAvailableSeats() / maxCapacity) : 0.0;
        double score = availabilityRatio * 40.0;
        if (hasWifi) score += 15.0;
        if (hasSockets) score += 20.0;
        if (hasAircon) score += 15.0;
        if (priceRange.equalsIgnoreCase("Budget") || priceRange.equalsIgnoreCase("$")) {
            score += 10.0;
        } else {
            score += 5.0;
        }
        return Math.min(100.0, score);
    }

    @Override
    public String toFileString() {
        return "CAFE|" + spaceId + "|" + name + "|" + location + "|" + maxCapacity + "|"
                + occupiedSeats + "|" + hasWifi + "|" + hasSockets + "|" + hasAircon + "|"
                + operatingHours + " (" + priceRange + ")";
    }
}
