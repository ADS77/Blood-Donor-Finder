package com.bd.blooddonorfinder.modules.donation.domain.model.donation;


/** Who said that the donation happened. */
public enum DonationConfirmation {
    REQUESTER,
    /** Support decided a dispute in the donor's favour. */
    ADMIN,
    /** The requester did not answer in time, so nobody really checked it. */
    AUTOMATIC
}
