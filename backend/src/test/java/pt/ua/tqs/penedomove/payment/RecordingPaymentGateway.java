package pt.ua.tqs.penedomove.payment;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import pt.ua.tqs.penedomove.payment.GatewayRegistration.Accepted;

/**
 * Test spy around the stateless {@link SimulatedPaymentGateway}: it records the references the sandbox accepted and
 * the ones removed, can make concurrent registrations wait for each other, and can make removals fail. Shared by the
 * tests of one Spring context, so each test calls {@link #reset()} first.
 */
public class RecordingPaymentGateway implements PaymentGateway {

    private static final Duration BARRIER_TIMEOUT= Duration.ofSeconds(10);

    private final PaymentGateway sandbox;
    private final List<String> registered= new CopyOnWriteArrayList<>();
    private final List<String> removed= new CopyOnWriteArrayList<>();
    private volatile CyclicBarrier registrations;
    private volatile boolean failRemovals;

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
