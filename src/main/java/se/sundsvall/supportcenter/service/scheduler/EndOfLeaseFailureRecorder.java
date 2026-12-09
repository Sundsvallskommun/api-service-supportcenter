package se.sundsvall.supportcenter.service.scheduler;

import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.scheduling.health.Dept44HealthUtility;
import se.sundsvall.supportcenter.integration.db.EndOfLeaseComputerRepository;
import se.sundsvall.supportcenter.integration.db.model.EndOfLeaseComputerEntity;

import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static se.sundsvall.supportcenter.integration.db.model.EndOfLeaseStatus.FAILED;
import static se.sundsvall.supportcenter.integration.db.model.EndOfLeaseStatus.UNKNOWN_TO_SYSMAN;
import static se.sundsvall.supportcenter.service.mapper.EndOfLeaseMapper.toErrorMessage;

/**
 * What the two end of lease runs do when something goes wrong.
 *
 * The runs disagree about what counts as a failure of the computer and what counts as the other end being unwell, and
 * that judgement stays with each of them. What happens once the judgement is made lives here: an attempt spent or not,
 * whether the computer is held back, when it is given up on, and what reaches the health endpoint. Carried in one
 * place because it is the policy of the feature, and two copies of it drift the first time one of them is changed.
 *
 * A dependency failure is written down two ways, because the runs answer one differently. The dispatch run carries on
 * to the next municipality, so the group it just tried is held back to keep it from filling the front of every page.
 * The lookup run stops, so there is nothing behind it left to protect and the computers of the call are left free for
 * the next run.
 */
@Component
class EndOfLeaseFailureRecorder {

	private static final Logger LOG = LoggerFactory.getLogger(EndOfLeaseFailureRecorder.class);

	private final EndOfLeaseComputerRepository endOfLeaseComputerRepository;
	private final Dept44HealthUtility dept44HealthUtility;
	private final int maximumAttempts;
	private final Duration dependencyFailureBackoff;

	EndOfLeaseFailureRecorder(
		final EndOfLeaseComputerRepository endOfLeaseComputerRepository,
		final Dept44HealthUtility dept44HealthUtility,
		@Value("${scheduler.end-of-lease.maximum-attempts}") final int maximumAttempts,
		@Value("${scheduler.end-of-lease.dependency-failure-backoff}") final Duration dependencyFailureBackoff) {

		this.endOfLeaseComputerRepository = endOfLeaseComputerRepository;
		this.dept44HealthUtility = dept44HealthUtility;
		this.maximumAttempts = maximumAttempts;
		this.dependencyFailureBackoff = dependencyFailureBackoff;
	}

	/**
	 * Spends one of a computer's attempts, and gives up on it once they are gone.
	 *
	 * @param computer     the computer that failed
	 * @param jobName      the run reporting it, which is the name its health indicator is registered under
	 * @param subject      what to call the computer in what a person reads, such as "serial number J123ABC"
	 * @param errorMessage what went wrong
	 */
	void recordFailedAttempt(final EndOfLeaseComputerEntity computer, final String jobName, final String subject, final String errorMessage) {
		if (spendAttempt(computer, errorMessage)) {
			computer.setStatus(FAILED);

			// Giving up on a computer is the definition of FAILED: nobody but a person can take it further. The run
			// itself swallows this, so without saying so here the only place it shows is the log.
			final var gaveUp = "Gave up on %s after %d attempts".formatted(subject, computer.getAttempts());
			LOG.warn("{}: {}", gaveUp, errorMessage);
			dept44HealthUtility.setHealthIndicatorUnhealthy(jobName, gaveUp);
		}

		endOfLeaseComputerRepository.save(computer);
	}

	/**
	 * Spends one of the attempts of a computer SysMan answered without, and gives up on it once they are gone.
	 *
	 * The attempts are spent as for any other failure of the computer's own, so a name that had only not reached SysMan
	 * yet still gets its tries. Giving up is where it differs: a computer SysMan still does not know on its last attempt
	 * has usually been removed from it, and nobody can take that further, so it is neither FAILED nor reported. Whatever
	 * the attempts before it fell on, the last one decides.
	 *
	 * @param computer     the computer SysMan did not recognize
	 * @param subject      what to call the computer in what a person reads, such as "computer name AB12345"
	 * @param errorMessage what SysMan answered
	 */
	void recordUnknownToSysMan(final EndOfLeaseComputerEntity computer, final String subject, final String errorMessage) {
		if (spendAttempt(computer, errorMessage)) {
			computer.setStatus(UNKNOWN_TO_SYSMAN);
			LOG.info("Gave up on {} after {} attempts, since SysMan does not know it: {}", subject, computer.getAttempts(), errorMessage);
		}

		endOfLeaseComputerRepository.save(computer);
	}

	/**
	 * @return whether that was the last attempt the computer had
	 */
	private boolean spendAttempt(final EndOfLeaseComputerEntity computer, final String errorMessage) {
		computer.setAttempts(computer.getAttempts() + 1);
		computer.setErrorMessage(toErrorMessage(errorMessage));

		return computer.getAttempts() >= maximumAttempts;
	}

	/**
	 * Records a dependency failure without spending an attempt, for a run that stops on one. No hold as in {@link
	 * #recordDependencyFailure}, since a run that stops has no later page to protect.
	 *
	 * @param computers the computers of the failed call
	 * @param jobName   the run, which is also the name of its health indicator
	 * @param reason    what could not be reached and why
	 */
	void noteDependencyFailure(final List<EndOfLeaseComputerEntity> computers, final String jobName, final String reason) {
		// Swallowed by the run, so the scheduler aspect never sees it. Said here or an outage is invisible until the
		// queue has aged enough for the queue indicator to notice.
		LOG.warn("{}. The attempts of {} computer(s) are left untouched, and they are left free to be tried again on the next run.", reason, computers.size());
		dept44HealthUtility.setHealthIndicatorUnhealthy(jobName, reason);

		// The queue indicator reads the reason off the oldest waiting computer, likely one of these.
		computers.forEach(computer -> {
			computer.setErrorMessage(toErrorMessage(reason));
			endOfLeaseComputerRepository.save(computer);
		});
	}

	/**
	 * Records that the other end could not be reached, which is no fact about any of these computers and costs them
	 * nothing. The reason is written on every row so that a queue standing still can be read off it.
	 *
	 * @param computers the computers the call was for
	 * @param jobName   the run reporting it, which is the name its health indicator is registered under
	 * @param reason    what could not be reached and why, in the words of the run that found out
	 */
	void recordDependencyFailure(final List<EndOfLeaseComputerEntity> computers, final String jobName, final String reason) {
		// The run carries on and swallows this, so the scheduler aspect never sees it. Said here instead, or an outage
		// is invisible until the queue has aged enough for the queue indicator to notice.
		LOG.warn("{}. The attempts of {} computer(s) are left untouched, and they are held back for {}.", reason, computers.size(), dependencyFailureBackoff);
		dept44HealthUtility.setHealthIndicatorUnhealthy(jobName, reason);

		// Held back rather than left free to be picked up again on the very next pass. Costing no attempt is what keeps
		// an outage from draining the queue into FAILED, but it is also what lets such a row keep its place at the front
		// of every page for good, and a page worth of them stops everyone behind them.
		final var retryAfter = now(systemDefault()).plus(dependencyFailureBackoff);

		computers.forEach(computer -> {
			computer.setErrorMessage(toErrorMessage(reason));
			computer.setRetryAfter(retryAfter);
			endOfLeaseComputerRepository.save(computer);
		});
	}
}
