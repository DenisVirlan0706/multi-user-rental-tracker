package service;

import domain.User;

public class Session {

    private User currentUser;

    public boolean isLoggedIn() {
        return currentUser != null;
    }

    public void login(User user) {
        if (user == null) {
            throw new IllegalArgumentException("User must not be null");
        }
        this.currentUser = user;
    }

    public void logout() {
        this.currentUser = null;
    }

    public User getCurrentUser() {
        if (currentUser == null) {
            throw new IllegalStateException("No user is logged in");
        }
        return currentUser;
    }
}