
package umstudyspot;

import java.util.Scanner;

public class UserManagementTest {

    public static void main(String[] args) {

        Scanner sc = new Scanner(System.in);

        UserManager manager = new UserManager();

        System.out.println("===== USER REGISTRATION =====");

        try {

            System.out.print("Enter role (Student/Admin): ");
            String role = sc.nextLine();

            System.out.print("Enter user ID: ");
            String id = sc.nextLine();

            System.out.print("Enter username: ");
            String username = sc.nextLine();

            System.out.print("Enter password: ");
            String password = sc.nextLine();

            System.out.print("Enter name: ");
            String name = sc.nextLine();

            manager.registerUser(
                role, id, username, password, name
            );

            System.out.println("Registration successful!");

        }
        catch (UserManagementException e) {

            System.out.println(
                "Registration failed: " + e.getMessage()
            );
        }

        System.out.println("\n===== USER LOGIN =====");

        System.out.print("Enter username: ");
        String loginUsername = sc.nextLine();

        System.out.print("Enter password: ");
        String loginPassword = sc.nextLine();

        User loggedInUser = manager.login(
            loginUsername, loginPassword
        );

        if (loggedInUser != null) {

            System.out.println("Login successful!");

            System.out.println(
                "Welcome, " + loggedInUser.getName()
            );

            System.out.println(
                "Role: " + loggedInUser.getRole()
            );

        }
        else {

            System.out.println(
                "Invalid username or password."
            );
        }

        System.out.println("\n===== REGISTERED USERS =====");

        manager.displayUsers();

        System.out.println(
            "\nTotal users: " + manager.getUserCount()
        );

        sc.close();
    }
}
