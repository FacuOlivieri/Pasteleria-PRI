package com.pasteleriaPri.Pasteleria.service;

public interface IPasswordResetService {

    /**
     * Emails a password reset link if the address belongs to a CLIENT account. Runs in the
     * background and says nothing back, so callers cannot tell whether the account exists.
     */
    void requestReset(String email);

    /** True when the link exists, has not expired and belongs to a CLIENT account. Does not spend it. */
    boolean isLinkValid(String token);

    /**
     * Changes the password and spends the link. False when the link is not valid; a bad or
     * mismatched password throws InvalidClientDataException and keeps the link.
     */
    boolean resetPassword(String token, String password, String confirm);
}
