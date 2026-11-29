package com.mayureshpatel.pfdataservice.dto.merchant;

import lombok.Builder;

import java.util.List;

/**
 * A merchant as the API returns it. The counts and {@code similarNames} are filled in only by the
 * merchant list (PF-320, PF-986); everywhere else they read 0 and an empty list.
 *
 * @param id               the merchant id
 * @param userId           the owning user's id
 * @param name             the merchant's name
 * @param city             the optional city
 * @param state            the optional state
 * @param postalCode       the optional postal code
 * @param country          the optional country
 * @param linkCount        how many transaction descriptions are linked to it
 * @param ruleCount        how many rules assign it
 * @param transactionCount how many live transactions use it
 * @param similarNames     up to three of the user's other merchants whose names share this one's
 *                         as a whole-word prefix ("Kroger" and "Kroger Fuel Center")
 */
@Builder
public record MerchantDto(
        Long id,
        Long userId,
        String name,
        String city,
        String state,
        String postalCode,
        String country,
        int linkCount,
        int ruleCount,
        int transactionCount,
        List<String> similarNames
) {

    /** an absent similar-names list reads as empty, so the wire field is never null. */
    public MerchantDto {
        similarNames = similarNames == null ? List.of() : List.copyOf(similarNames);
    }
}
