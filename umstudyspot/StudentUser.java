package umstudyspot;


public class StudentUser extends User {

    private String checkedInSpaceID;

    public StudentUser(String userID, String username,
                       String password, String name) {

        super(userID, username, password, name);

        checkedInSpaceID = "";
    }

    @Override
    public String getRole() {
        return "Student";
    }

    public boolean isCheckedIn() {
        return !checkedInSpaceID.isEmpty();
    }

    public String getCheckedInSpaceID() {
        return checkedInSpaceID;
    }

    public boolean checkIn(String spaceID) {

        if (isCheckedIn()) {
            return false;
        }

        checkedInSpaceID = spaceID;
        return true;
    }

    public boolean checkOut(String spaceID) {

        if (!isCheckedIn()) {
            return false;
        }

        if (!checkedInSpaceID.equals(spaceID)) {
            return false;
        }

        checkedInSpaceID = "";
        return true;
    }
}

