package com.mindspace.notifications.dto;

/**
 * How many notifications "mark all read" actually marked.
 *
 * @param marked the number updated. Zero when everything was already read,
 *               which is not an error - the caller tapped a button whose work
 *               was already done.
 */
public record MarkAllReadResponse(int marked) {
}
