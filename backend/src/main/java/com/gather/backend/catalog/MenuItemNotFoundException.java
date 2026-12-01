package com.gather.backend.catalog;

public class MenuItemNotFoundException extends RuntimeException {
    public MenuItemNotFoundException(String menuItemId) {
        super("Menu item not found: " + menuItemId);
    }
}
