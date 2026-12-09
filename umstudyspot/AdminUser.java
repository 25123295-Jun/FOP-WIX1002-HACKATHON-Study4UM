package umstudyspot;


public class AdminUser extends User {

    public AdminUser(String userID, String username,
                     String password, String name) {

        super(userID, username, password, name);
    }

    @Override
    public String getRole() {
        return "Admin";
    }
}

