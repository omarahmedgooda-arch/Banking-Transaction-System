package com.ershein.model;

/**
 * An in-app message: "5od balak". title/message are English; titleAr/messageAr hold the Arabic text when the server
 * wrote one (otherwise the app translates the English itself).
 */
public record Notification(long id, long userId, String kind, String title, String message,
                           boolean read, long createdAt, String titleAr, String messageAr) {
}
