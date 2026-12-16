package com.pasteleriaPri.Pasteleria.service;

public interface IPasswordResetService {

    /**
     * Emails a password reset link if the address belongs to a CLIENT account. Runs in the
     * background and says nothing back, so callers cannot tell whether the account exists.
     */
    void requestReset(String email);
}
