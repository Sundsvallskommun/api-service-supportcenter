package se.sundsvall.supportcenter.integration.db.model;

/**
 * The state a computer is in on its way to being sent its message via SysMan.
 */
public enum EndOfLeaseStatus {

	/**
	 * Waiting to be picked up, or waiting to be picked up again after an attempt that did not succeed.
	 */
	PENDING,

	/**
	 * The message has been sent to the computer via SysMan. Terminal.
	 */
	SENT,

	/**
	 * The attempts are used up and the computer needs to be looked at by a human. Terminal until someone puts it back to
	 * PENDING.
	 */
	FAILED,

	/**
	 * SysMan still did not know the computer name when the attempts ran out, typically because the computer has already
	 * been removed from SysMan. Usually nobody can take it further, so unlike FAILED it is not reported on the health
	 * endpoint. Terminal until someone puts it back to PENDING.
	 */
	UNKNOWN_TO_SYSMAN,

	/**
	 * A computer name that should not get a message, recognized by the letters its asset tag starts with. Stored rather
	 * than dropped, so that the batch still holds every computer the sender listed and a batch that arrives again is
	 * still recognized as the one already stored. Never picked up, and terminal.
	 */
	EXCLUDED
}
