package umstudyspot;


public abstract class User {

    private String userID;
    private String username;
    private String password;
    private String name;

    public User(String userID, String username,
                String password, String name) {

        this.userID = userID;
        this.username = username;
        this.password = password;
        this.name = name;
    }

    public String getUserID() {
        return userID;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getName() {
        return name;
    }

    public abstract String getRole();

    public String toFileString() {
        return userID + "|" + username + "|" +
               password + "|" + name + "|" + getRole();
    }
}



