package umstudyspot;

/**
 * Represents a silent library study zone at Universiti Malaya.
 */
public class LibraryZone extends StudySpace {

    private boolean is24Hours;

    public LibraryZone(String spaceId, String name, String location, int maxCapacity,
                       int occupiedSeats, boolean hasWifi, boolean hasSockets,
                       boolean hasAircon, boolean is24Hours) {
        super(spaceId, name, location, maxCapacity, occupiedSeats, hasWifi, hasSockets, hasAircon);
        this.is24Hours = is24Hours;
    }

    public boolean is24Hours() {
        return is24Hours;
    }

    public void set24Hours(boolean is24Hours) {
        this.is24Hours = is24Hours;
    }

    @Override
    public String getSpaceType() {
        return is24Hours ? "Library Zone (24-Hour)" : "Library Zone";
    }

    @Override
    public String getRules() {
        String baseRule = "Strict silence required; keep phones on silent mode; no food or uncovered drinks.";
        if (is24Hours) {
            return baseRule + " Open 24/7 with UM Student Matrix Card access.";
        }
        return baseRule;
    }

    @Override
    public double calculateSuitabilityScore() {
        double availabilityRatio = (maxCapacity > 0) ? ((double) getAvailableSeats() / maxCapacity) : 0.0;
        double score = availabilityRatio * 50.0;
        if (hasWifi) score += 15.0;
        if (hasSockets) score += 15.0;
        if (hasAircon) score += 10.0;
        if (is24Hours) score += 10.0;
        return Math.min(100.0, score);
    }

    @Override
    public String toFileString() {
        return "LIBRARY|" + spaceId + "|" + name + "|" + location + "|" + maxCapacity + "|"
                + occupiedSeats + "|" + hasWifi + "|" + hasSockets + "|" + hasAircon + "|" + is24Hours;
    }
}
