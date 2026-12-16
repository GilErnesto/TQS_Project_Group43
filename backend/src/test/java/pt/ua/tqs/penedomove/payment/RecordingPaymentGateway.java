package pt.ua.tqs.penedomove.payment;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Accepted;

/**
 * Test spy around the stateless {@link SimulatedPaymentGateway}: it records the references the sandbox accepted, the
 * ones removed and the charges sent, can make concurrent registrations wait for each other, can hold the first charge
 * until the test releases it, and can make removals fail. Shared by the tests of one Spring context, so each test
 * calls {@link #reset()} first.
 */
public class RecordingPaymentGateway implements PaymentGateway {

    private static final Duration BARRIER_TIMEOUT= Duration.ofSeconds(10);

    private final PaymentGateway sandbox;
    private final List<String> registered= new CopyOnWriteArrayList<>();
    private final List<String> removed= new CopyOnWriteArrayList<>();
    private final List<SentCharge> charges= new CopyOnWriteArrayList<>();
    private volatile CyclicBarrier registrations;
    private volatile boolean failRemovals;
    private volatile HeldCharge held;

    /** A charge sent to the sandbox and its answer. */
    public record SentCharge(String reference, BigDecimal amount, String idempotencyKey, GatewayCharge answer) {
    }

    /**
     * The first charge sent after {@link #holdFirstCharge()}: it has been answered and waits, inside its transaction,
     * until the test calls {@link #release()}. Later charges are not held.
     */
    public static final class HeldCharge {

        private final CountDownLatch reached= new CountDownLatch(1);
        private final CountDownLatch released= new CountDownLatch(1);
        private boolean taken;

        private synchronized boolean take() {
            if (taken) {
                return false;
            }
            taken= true;
            return true;
        }

        /** Waits until the first charge reached the sandbox; false after {@link #BARRIER_TIMEOUT}. */
        public boolean awaitReached() throws InterruptedException {
            return reached.await(BARRIER_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        }

        public void release() {
            released.countDown();
        }

        private void hold() {
            reached.countDown();
            try {
                released.await(BARRIER_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public RecordingPaymentGateway(PaymentGateway sandbox) {
        this.sandbox= sandbox;
    }

    @Override
    public GatewayRegistration register(PaymentMethodDetails details) {
        var registration= sandbox.register(details);
        if (registration instanceof Accepted accepted) {
            registered.add(accepted.reference());
        }
        awaitOtherRegistrations();
        return registration;
    }

    @Override
    public void remove(String reference) {
        if (failRemovals) {
            throw new IllegalStateException("The payment sandbox is unavailable.");
        }
        sandbox.remove(reference);
        removed.add(reference);
    }

    @Override
    public GatewayCharge charge(String reference, BigDecimal amount, String idempotencyKey) {
        var answer= sandbox.charge(reference, amount, idempotencyKey);
        charges.add(new SentCharge(reference, amount, idempotencyKey, answer));
        var hold= held;
        if (hold != null && hold.take()) {
            hold.hold();
        }
        return answer;
    }

    @Override
    public void refund(String transactionReference, BigDecimal amount, String idempotencyKey) {
        sandbox.refund(transactionReference, amount, idempotencyKey);
    }

    /** Charges sent to the sandbox, in order. */
    public List<SentCharge> charges() {
        return List.copyOf(charges);
    }

    /** Holds the next charge, after the sandbox answered, until the returned handle is released. */
    public HeldCharge holdFirstCharge() {
        var hold= new HeldCharge();
        held= hold;
        return hold;
    }

    /** References the sandbox accepted, in order. */
    public List<String> registered() {
        return List.copyOf(registered);
    }

    /** References removed from the sandbox, in order. */
    public List<String> removed() {
        return List.copyOf(removed);
    }

    /**
     * Makes each registration wait, after the sandbox answered, until {@code parties} registrations got that far, so
     * that concurrent requests all race for the database at once. Gives up after {@link #BARRIER_TIMEOUT}.
     */
    public void holdRegistrationsUntil(int parties) {
        registrations= new CyclicBarrier(parties);
    }

    public void failRemovals() {
        failRemovals= true;
    }

    public void reset() {
        registered.clear();
        removed.clear();
        charges.clear();
        var hold= held;
        if (hold != null) {
            hold.release();
        }
        held= null;
        registrations= null;
        failRemovals= false;
    }

    private void awaitOtherRegistrations() {
        var barrier= registrations;
        if (barrier == null) {
            return;
        }
        try {
            barrier.await(BARRIER_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (BrokenBarrierException | TimeoutException e) {
            // Carry on alone: the test's assertions then show what went wrong.
        }
    }
}
