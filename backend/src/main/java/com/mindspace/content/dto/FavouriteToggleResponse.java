package com.mindspace.content.dto;

/**
 * The result of favouriting or unfavouriting a library item.
 *
 * @param favourited whether the item is in the caller's favourites now
 */
public record FavouriteToggleResponse(boolean favourited) {
}
