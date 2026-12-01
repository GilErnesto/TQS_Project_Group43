package pt.ua.tqs.penedomove.account;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.regex.Pattern;
import pt.ua.tqs.penedomove.mail.Email;

class MutableClock extends Clock {

    private static final Pattern TOKEN= Pattern.compile("token=([A-Za-z0-9_-]+)");

    private Instant now;

    MutableClock(Instant now) {
        this.now= now;
    }

    void advance(Duration duration) {
        now= now.plus(duration);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return now;
    }

    static String tokenIn(Email email) {
        var matcher= TOKEN.matcher(email.body());
        if (!matcher.find()) {
            throw new IllegalStateException("No token link in the email");
        }
        return matcher.group(1);
    }
}
