package umstudyspot;

/**
 * Represents a group discussion room or collaborative student lounge at Universiti Malaya.
 */
public class DiscussionRoom extends StudySpace {

    private boolean hasProjectorOrWhiteboard;

    public DiscussionRoom(String spaceId, String name, String location, int maxCapacity,
                          int occupiedSeats, boolean hasWifi, boolean hasSockets,
                          boolean hasAircon, boolean hasProjectorOrWhiteboard) {
        super(spaceId, name, location, maxCapacity, occupiedSeats, hasWifi, hasSockets, hasAircon);
        this.hasProjectorOrWhiteboard = hasProjectorOrWhiteboard;
    }

    public boolean isHasProjectorOrWhiteboard() {
        return hasProjectorOrWhiteboard;
    }

    public void setHasProjectorOrWhiteboard(boolean hasProjectorOrWhiteboard) {
        this.hasProjectorOrWhiteboard = hasProjectorOrWhiteboard;
    }

    @Override
    public String getSpaceType() {
        return hasProjectorOrWhiteboard ? "Discussion Room (Projector/Whiteboard)" : "Discussion Room";
    }

    @Override
    public String getRules() {
        String rule = "Group discussions allowed at moderate volume; clean up tables before leaving.";
        if (hasProjectorOrWhiteboard) {
            return rule + " Projector/whiteboard available for group presentations.";
        }
        return rule;
    }

    @Override
    public double calculateSuitabilityScore() {
        double availabilityRatio = (maxCapacity > 0) ? ((double) getAvailableSeats() / maxCapacity) : 0.0;
        double score = availabilityRatio * 45.0;
        if (hasWifi) score += 15.0;
        if (hasSockets) score += 15.0;
        if (hasAircon) score += 10.0;
        if (hasProjectorOrWhiteboard) score += 15.0;
        return Math.min(100.0, score);
    }

    @Override
    public String toFileString() {
        return "DISCUSSION|" + spaceId + "|" + name + "|" + location + "|" + maxCapacity + "|"
                + occupiedSeats + "|" + hasWifi + "|" + hasSockets + "|" + hasAircon + "|" + hasProjectorOrWhiteboard;
    }
}
