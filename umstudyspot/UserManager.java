
package umstudyspot;

import java.io.File;
import java.io.PrintWriter;
import java.util.Scanner;

public class UserManager {

    private User[] users;
    private int userCount;

    private final int MAX_USERS = 100;
    private final String FILE_NAME = "users.txt";

    // Constructor
    public UserManager() {

        users = new User[MAX_USERS];
        userCount = 0;

        loadUsers();
    }

    // Register a new user
    public boolean registerUser(
            String role,
            String userID,
            String username,
            String password,
            String name) throws UserManagementException {

        // Validate empty information
        if (userID == null || username == null ||
            password == null || name == null ||
            role == null) {

            throw new UserManagementException(
                "All fields are required!"
            );
        }

        if (userID.trim().isEmpty() ||
            username.trim().isEmpty() ||
            password.isEmpty() ||
            name.trim().isEmpty()) {

            throw new UserManagementException(
                "Fields cannot be empty!"
            );
        }

        // Validate file delimiters
        if (userID.contains("|") || username.contains("|") ||
            password.contains("|") || name.contains("|") ||
            userID.contains("\n") || username.contains("\n") ||
            password.contains("\n") || name.contains("\n")) {

            throw new UserManagementException(
                "Invalid characters in user information!"
            );
        }

        // Check duplicate user ID
        if (containsUserID(userID)) {

            throw new UserManagementException(
                "User ID already exists!"
            );
        }

        // Check duplicate username
        if (containsUsername(username)) {

            throw new UserManagementException(
                "Username already exists!"
            );
        }

        // Check array capacity
        if (userCount >= MAX_USERS) {

            throw new UserManagementException(
                "User storage is full!"
            );
        }

        User newUser;

        if (role.equalsIgnoreCase("Student")) {

            newUser = new StudentUser(
                userID, username, password, name
            );

        }
        else if (role.equalsIgnoreCase("Admin")) {

            newUser = new AdminUser(
                userID, username, password, name
            );

        }
        else {

            throw new UserManagementException(
                "Invalid user role!"
            );
        }

        // Add user to array
        users[userCount] = newUser;
        userCount++;

        saveUsers();

        return true;
    }

    // Check duplicate user ID
    private boolean containsUserID(String userID) {

        for (int i = 0; i < userCount; i++) {

            if (users[i].getUserID().equalsIgnoreCase(userID)) {
                return true;
            }
        }

        return false;
    }

    // Check duplicate username
    private boolean containsUsername(String username) {

        for (int i = 0; i < userCount; i++) {

            if (users[i].getUsername().equalsIgnoreCase(username)) {
                return true;
            }
        }

        return false;
    }

    // Login authentication
    public User login(String username, String password) {

        for (int i = 0; i < userCount; i++) {

            if (users[i].getUsername().equalsIgnoreCase(username) &&
                users[i].getPassword().equals(password)) {

                return users[i];
            }
        }

        return null;
    }

    // Save users to text file
    public void saveUsers() {

        try (PrintWriter writer =
             new PrintWriter(FILE_NAME)) {

            for (int i = 0; i < userCount; i++) {

                writer.println(users[i].toFileString());
            }

        }
        catch (Exception e) {

            System.out.println(
                "Error saving users: " + e.getMessage()
            );
        }
    }

    // Load users from text file
    public void loadUsers() {

        File file = new File(FILE_NAME);

        if (!file.exists()) {
            return;
        }

        try (Scanner sc = new Scanner(file)) {
            while (sc.hasNextLine()) {
                String line = sc.nextLine();

                String[] data = line.split("\\|", -1);

                if (data.length != 5) {
                    continue;
                }

                String userID = data[0];
                String username = data[1];
                String password = data[2];
                String name = data[3];
                String role = data[4];

                if (userCount >= MAX_USERS) {
                    break;
                }

                if (containsUserID(userID) ||
                    containsUsername(username)) {
                    continue;
                }

                User loadedUser = null;

                if (role.equalsIgnoreCase("Student")) {

                    loadedUser = new StudentUser(
                        userID, username, password, name
                    );

                }
                else if (role.equalsIgnoreCase("Admin")) {

                    loadedUser = new AdminUser(
                        userID, username, password, name
                    );

                }

                if (loadedUser != null) {

                    users[userCount] = loadedUser;
                    userCount++;
                }
            }

        }
        catch (Exception e) {

            System.out.println(
                "Error loading users: " + e.getMessage()
            );
        }
    }

    // Display registered users
    public void displayUsers() {

        for (int i = 0; i < userCount; i++) {

            System.out.println(
                users[i].getUserID() + " - " +
                users[i].getName() + " (" +
                users[i].getRole() + ")"
            );
        }
    }

    // Return total registered users
    public int getUserCount() {

        return userCount;
    }
}
